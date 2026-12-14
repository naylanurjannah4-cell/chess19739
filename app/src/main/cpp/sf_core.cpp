#include "sf_core.h"

#include <condition_variable>
#include <deque>
#include <iostream>
#include <mutex>
#include <streambuf>
#include <thread>
#include <chrono>

// main() Stockfish diganti nama lewat CMake: -Dmain=stockfish_main (hanya untuk main.cpp)
extern int stockfish_main(int argc, char* argv[]);

namespace {

class LineInBuf : public std::streambuf {
public:
    void push(const std::string& l) {
        std::lock_guard<std::mutex> lk(m_);
        q_.push_back(l + "\n");
        cv_.notify_one();
    }
    void close() {
        std::lock_guard<std::mutex> lk(m_);
        closed_ = true;
        cv_.notify_all();
    }
protected:
    int_type underflow() override {
        if (gptr() < egptr()) return traits_type::to_int_type(*gptr());
        std::unique_lock<std::mutex> lk(m_);
        cv_.wait(lk, [&] { return !q_.empty() || closed_; });
        if (q_.empty()) return traits_type::eof();
        cur_ = q_.front();
        q_.pop_front();
        setg(&cur_[0], &cur_[0], &cur_[0] + cur_.size());
        return traits_type::to_int_type(*gptr());
    }
private:
    std::mutex m_;
    std::condition_variable cv_;
    std::deque<std::string> q_;
    std::string cur_;
    bool closed_ = false;
};

class LineOutBuf : public std::streambuf {
public:
    bool pop(std::string& l, int timeoutMs) {
        std::unique_lock<std::mutex> lk(m_);
        if (!cv_.wait_for(lk, std::chrono::milliseconds(timeoutMs), [&] { return !q_.empty(); }))
            return false;
        l = q_.front();
        q_.pop_front();
        return true;
    }
protected:
    int_type overflow(int_type c) override {
        if (c == traits_type::eof()) return traits_type::not_eof(c);
        std::lock_guard<std::mutex> lk(m_);
        if (c == '\n') {
            q_.push_back(buf_);
            buf_.clear();
            cv_.notify_one();
        } else if (c != '\r') {
            buf_.push_back(static_cast<char>(c));
        }
        return c;
    }
private:
    std::mutex m_;
    std::condition_variable cv_;
    std::deque<std::string> q_;
    std::string buf_;
};

LineInBuf  gIn;
LineOutBuf gOut;
std::thread gThread;
bool gStarted = false;

} // namespace

bool sf_start() {
    if (gStarted) return true;
    gStarted = true;
    std::cin.rdbuf(&gIn);
    std::cout.rdbuf(&gOut);
    gThread = std::thread([] {
        char name[] = "stockfish";
        char* argv[] = { name, nullptr };
        stockfish_main(1, argv);
    });
    return true;
}

void sf_send(const std::string& line) { gIn.push(line); }

bool sf_read(std::string& line, int timeoutMs) { return gOut.pop(line, timeoutMs); }

void sf_stop() {
    if (!gStarted) return;
    gIn.push("quit");
    gIn.close();
    if (gThread.joinable()) gThread.join();
    gStarted = false;
}
