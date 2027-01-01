"""Narrow deterministic PNG sample decoder, no SDK, Pillow or network.
Held targeting ordinary launcher assets only. Non-interlaced 8-bit samples
or packed 1/2/4/8-bit grayscale/palette; unsupported actual inputs HOLD.
"""
import hashlib,struct,zlib

def need(x):
    if not x:raise ValueError("launcher PNG held")

def paeth(a,b,c):
    p=a+b-c;da=abs(p-a);db=abs(p-b);dc=abs(p-c)
    return a if da<=db and da<=dc else b if db<=dc else c

def decoded_rgba(data,n):
    need(type(data) is bytes and type(n) is int and 1<=n<=288 and 33<len(data)<=1_000_000)
    need(data[:8]==b"\x89PNG\r\n\x1a\n")
    pos=8; ihdr=None; palette=None; trans=None; idats=[]; ended=False; seen_idat=False; closed_idat=False
    chunks=0
    while pos<len(data):
        need(pos+12<=len(data));size=struct.unpack_from(">I",data,pos)[0]
        kind=data[pos+4:pos+8];end=pos+12+size
        need(end<=len(data) and all(65<=c<=90 or 97<=c<=122 for c in kind) and 65<=kind[2]<=90)
        content=data[pos+8:pos+8+size];crc=struct.unpack_from(">I",data,pos+8+size)[0]
        need(zlib.crc32(kind+content)&0xffffffff==crc)
        chunks+=1;need(chunks<=4096)
        pos=end
        if ihdr is None:need(kind==b"IHDR")
        if kind==b"IHDR":
            need(ihdr is None and size==13)
            w,h,depth,ct,compress,flt,inter=struct.unpack(">IIBBBBB",content)
            need(w==h==n and compress==flt==inter==0)
            need(ct in (0,2,3,4,6) and depth in ((1,2,4,8) if ct in (0,3) else (8,)))
            ihdr=(depth,ct)
        elif kind==b"PLTE":
            need(not seen_idat and palette is None and trans is None and ihdr[1] in (2,3,6) and 0<size<=768 and size%3==0)
            palette=[tuple(content[i:i+3]) for i in range(0,size,3)]
            if ihdr[1]==3:need(len(palette)<=1<<ihdr[0])
        elif kind==b"tRNS":
            need(not seen_idat and trans is None)
            depth,ct=ihdr
            if ct==3:
                need(palette is not None and 1<=size<=len(palette));trans=content
            elif ct==0:
                need(size==2);trans=struct.unpack(">H",content)[0];need(trans<(1<<depth))
            elif ct==2:
                need(size==6);trans=struct.unpack(">HHH",content);need(all(x<=255 for x in trans))
            else:need(False)
        elif kind==b"IDAT":
            need(not closed_idat and (ihdr[1]!=3 or palette is not None));seen_idat=True;idats.append(content)
        elif kind==b"IEND":
            need(size==0 and seen_idat and pos==len(data));ended=True;break
        else:
            # Reject critical chunks and animation; preserve opaque sample
            # comparison, not ICC/gamma/display appearance claims.
            need(97<=kind[0]<=122 and kind not in (b"acTL",b"fcTL",b"fdAT"))
            if seen_idat:closed_idat=True
    need(ended and ihdr is not None)
    depth,ct=ihdr;channels={0:1,2:3,3:1,4:2,6:4}[ct]
    rowlen=(n*channels*depth+7)//8;bpp=(channels*depth+7)//8
    want=n*(rowlen+1);z=zlib.decompressobj();raw=z.decompress(b"".join(idats),want+1)
    need(z.eof and not z.unused_data and not z.unconsumed_tail and len(raw)==want)
    prev=bytearray(rowlen);rgba=bytearray();samplemask=(1<<depth)-1
    for rowidx in range(n):
        base=rowidx*(rowlen+1);ft=raw[base];need(ft<=4)
        row=bytearray(raw[base+1:base+1+rowlen])
        for i in range(rowlen):
            a=row[i-bpp] if i>=bpp else 0;b=prev[i];c=prev[i-bpp] if i>=bpp else 0
            predictor=(0,a,b,(a+b)//2,paeth(a,b,c))[ft]
            row[i]=(row[i]+predictor)&255
        prev=row
        if depth<8:
            samples=[(row[j*depth//8]>>(8-depth-j*depth%8))&samplemask for j in range(n)]
        else:samples=row
        for i in range(n):
            q=samples[i*channels:(i+1)*channels]
            if ct==0:
                v=q[0]*255//samplemask;rgba.extend((v,v,v,0 if q[0]==trans else 255))
            elif ct==2:
                rgb=tuple(q);rgba.extend((*rgb,0 if rgb==trans else 255))
            elif ct==3:
                k=q[0];need(k<len(palette));rgba.extend((*palette[k],trans[k] if trans is not None and k<len(trans) else 255))
            elif ct==4:rgba.extend((q[0],q[0],q[0],q[1]))
            else:rgba.extend(q)
    need(len(rgba)==n*n*4);return bytes(rgba)

def pixels(data,n):
    return hashlib.sha256(decoded_rgba(data,n)).hexdigest()
