import sys, json, os, base64
CACHE={}
def uri(pset,name):
    k=(pset,name)
    if k not in CACHE:
        CACHE[k]='data:image/svg+xml;base64,'+base64.b64encode(open(f'/tmp/lila/src/public/piece/{pset}/{name}.svg','rb').read()).decode()
    return CACHE[k]
from playwright.sync_api import sync_playwright
PIECES="/tmp/lila/src/public/piece"
SETS=sys.argv[1].split(',')
BOARDS={'brown':('#f0d9b5','#b58863'),'green':('#eeeed2','#769656'),'blue':('#dee3e6','#8ca2ad'),'purple':('#efefef','#8877b7'),'gray':('#e0e0e0','#9a9a9a')}
POS={'start':"rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR",
 'mid1':"r1bq1rk1/pp2bppp/2n1pn2/2pp4/3P1B2/2PBPN2/PP1N1PPP/R2QK2R",
 'mid2':"r2qr1k1/1b1nbppp/p2pp3/1p4B1/3NP3/1BN2Q2/PPP2PPP/2KR3R",
 'end':"8/5pk1/6p1/3q4/8/1Q4P1/5PK1/3R4"}
def html(fen,pset,board,cell,off):
    l,d=BOARDS[board]
    rows=fen.split('/')
    out=[f'<body style="margin:0;background:#222"><div style="position:absolute;left:{off[0]}px;top:{off[1]}px">']
    for r,row in enumerate(rows):
        f=0
        for ch in row:
            if ch.isdigit(): f+=int(ch); continue
            col='w' if ch.isupper() else 'b'
            out.append(f'<img src="{uri(pset,col+ch.upper())}" style="position:absolute;left:{f*cell}px;top:{r*cell}px;width:{cell}px;height:{cell}px">'); f+=1
    bg=[]
    for r in range(8):
        for c in range(8):
            bg.append(f'<div style="position:absolute;left:{c*cell}px;top:{r*cell}px;width:{cell}px;height:{cell}px;background:{l if (r+c)%2==0 else d}"></div>')
    return out[0]+''.join(bg)+''.join(out[1:])+'</div></body>'
with sync_playwright() as p:
    b=p.chromium.launch(); pg=b.new_page(viewport={'width':760,'height':900})
    for s in SETS:
        for pn,fen in POS.items():
            boards=list(BOARDS) if pn!='start' else ['brown','green']
            for bd in boards:
                if bd in('purple','gray') and pn!='mid1': continue
                if bd=='blue' and pn=='end': pass
                pg.set_content(html(fen,s,bd,80,(40,120)))
                pg.wait_for_timeout(60)
                pg.screenshot(path=f"/tmp/themes/{s}__{bd}__{pn}.png")
    b.close()
