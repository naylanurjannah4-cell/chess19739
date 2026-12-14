// Pembungkus Stockfish: menjalankan main() Stockfish di thread sendiri,
// stdin/stdout-nya diganti antrean baris supaya bisa dipakai dari JNI.
#pragma once
#include <string>

bool sf_start();                              // jalankan engine (sekali)
void sf_send(const std::string& line);        // kirim perintah UCI
bool sf_read(std::string& line, int timeoutMs); // baca satu baris keluaran; false jika timeout
void sf_stop();                               // kirim "quit" dan tunggu thread selesai
