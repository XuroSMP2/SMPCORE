"""Zeichnet die Galaxie-Item-Icons (16x16) fuer die Squizyy-Tools und -Ruestung."""
import io
from PIL import Image, ImageDraw
K=(18,6,31,255)
def shade(t, dark=(70,24,150), mid=(138,60,240), light=(200,150,255)):
    # t 0 (oben/hell) .. 1 (unten/dunkel)
    a,b,c=(light,mid,dark)
    if t<.5: u=t/.5; col=[int(a[i]+(b[i]-a[i])*u) for i in range(3)]
    else: u=(t-.5)/.5; col=[int(b[i]+(c[i]-b[i])*u) for i in range(3)]
    return tuple(col)+(255,)
GOLD=(255,200,61,255); GOLD2=(185,128,26,255); WHITE=(255,255,255,255)
def finish(mask_img, sparkles):
    """mask_img: RGBA 16x16 mit gefuellten Pixeln -> Kontur + Sterne"""
    w,h=mask_img.size; out=Image.new('RGBA',(w,h),(0,0,0,0)); px=mask_img.load(); o=out.load()
    for y in range(h):
        for x in range(w):
            if px[x,y][3]==0:
                for dx,dy in ((1,0),(-1,0),(0,1),(0,-1)):
                    nx,ny=x+dx,y+dy
                    if 0<=nx<w and 0<=ny<h and px[nx,ny][3]>0: o[x,y]=K; break
    for y in range(h):
        for x in range(w):
            if px[x,y][3]>0: o[x,y]=px[x,y]
    for x,y,c in sparkles:
        if 0<=x<w and 0<=y<h: o[x,y]=c
    return out
def new(): return Image.new('RGBA',(16,16),(0,0,0,0))
def grad_poly(d, pts, y0=0, y1=15):
    pass
def fill_shade(img, poly):
    m=Image.new('L',(16,16),0); ImageDraw.Draw(m).polygon(poly,fill=255)
    p=img.load(); mp=m.load()
    for y in range(16):
        for x in range(16):
            if mp[x,y]: p[x,y]=shade(min(1,max(0,(y+x*0.4-2)/18)))
def line(img,a,b,col,w=1):
    ImageDraw.Draw(img).line([a,b],fill=col,width=w)
def pickaxe():
    i=new(); fill_shade(i,[(3,5),(6,2),(11,2),(14,5),(14,8),(12,6),(8,5),(5,7)]); line(i,(3,14),(11,6),GOLD2); line(i,(4,14),(12,6),GOLD)
    return finish(i,[(7,3,WHITE),(12,4,(255,230,150,255)),(2,2,GOLD),(14,13,(220,170,255,255))])
def sword():
    i=new(); fill_shade(i,[(11,1),(14,1),(14,4),(6,12),(4,10)]); line(i,(3,9),(7,13),GOLD,1); line(i,(3,10),(7,14),GOLD2,1)
    line(i,(2,13),(3,12),GOLD2); i.putpixel((1,14),(120,60,230,255)); i.putpixel((2,14),GOLD)
    return finish(i,[(12,2,WHITE),(10,4,(230,200,255,255)),(2,3,GOLD),(13,12,(255,230,150,255))])
def axe():
    i=new(); fill_shade(i,[(8,2),(12,1),(15,4),(14,8),(11,8),(9,5)]); line(i,(2,14),(10,6),GOLD2); line(i,(3,14),(11,6),GOLD)
    return finish(i,[(12,3,WHITE),(14,6,(255,230,150,255)),(2,3,GOLD),(6,13,(220,170,255,255))])
def helmet():
    i=new(); fill_shade(i,[(3,6),(4,3),(8,2),(12,3),(13,6),(13,13),(10,13),(10,9),(6,9),(6,13),(3,13)]); ImageDraw.Draw(i).rectangle((3,7,12,7),fill=GOLD)
    return finish(i,[(6,4,WHITE),(10,3,(255,230,150,255)),(8,7,(255,255,255,255))])
def chestplate():
    i=new(); fill_shade(i,[(1,3),(5,2),(6,4),(9,4),(10,2),(14,3),(14,8),(12,8),(12,14),(3,14),(3,8),(1,8)]); line(i,(8,6),(8,12),GOLD,1); line(i,(6,8),(10,8),GOLD,1)
    return finish(i,[(4,4,WHITE),(11,5,(255,230,150,255)),(8,9,WHITE)])
def leggings():
    i=new(); fill_shade(i,[(3,2),(13,2),(13,7),(12,14),(9,14),(8,8),(7,14),(4,14),(3,7)]); ImageDraw.Draw(i).rectangle((3,3,12,3),fill=GOLD)
    return finish(i,[(5,5,WHITE),(11,6,(255,230,150,255))])
def boots():
    i=new(); fill_shade(i,[(2,4),(6,4),(6,9),(10,9),(14,11),(14,13),(2,13)]); ImageDraw.Draw(i).rectangle((2,12,13,12),fill=GOLD)
    return finish(i,[(3,6,WHITE),(10,10,(255,230,150,255))])
SPRITES={'pickaxe':pickaxe,'sword':sword,'axe':axe,'helmet':helmet,'chestplate':chestplate,'leggings':leggings,'boots':boots}
def png(name):
    im=SPRITES[name](); b=io.BytesIO(); im.save(b,'PNG'); return b.getvalue()
if __name__=='__main__':
    sheet=Image.new('RGBA',(7*17*8,17*8),(40,25,60,255))
    for i,n in enumerate(SPRITES):
        sheet.alpha_composite(SPRITES[n]().resize((128,128),Image.NEAREST),(i*136,4))
    sheet.save('/tmp/sq/galaxy_items.png')
