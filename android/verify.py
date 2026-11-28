import struct,zlib,hashlib,sys
d=open(sys.argv[1],'rb').read()
assert d[:8]==b'dex\n035\0'
assert struct.unpack('<I',d[8:12])[0]==zlib.adler32(d[12:])&0xffffffff, 'adler'
assert d[12:32]==hashlib.sha1(d[32:]).digest(),'sha1'
h=struct.unpack('<8s4s20sIIIIIIIIIIIIIIIIIIII',d[:0x70])
fs,hs,end,ls,lo,mo,ns,so,nt,to,np_,po,nf,fo,nm,mo2,nc,co,ds,do=h[3:]
assert fs==len(d) and hs==0x70 and end==0x12345678
def uleb(p):
    r=s=0
    while True:
        b=d[p];p+=1;r|=(b&0x7f)<<s;s+=7
        if b<0x80:return r,p
def S(i):
    o=struct.unpack_from('<I',d,so+4*i)[0];n,p=uleb(o);s=d[p:p+n].decode();assert d[p+n]==0;return s
strs=[S(i) for i in range(ns)];assert strs==sorted(strs)
T=[strs[struct.unpack_from('<I',d,to+4*i)[0]] for i in range(nt)]
def P(i):
    sh,rt,pa=struct.unpack_from('<III',d,po+12*i)
    ps=[]
    if pa:
        n=struct.unpack_from('<I',d,pa)[0];ps=[T[struct.unpack_from('<H',d,pa+4+2*k)[0]] for k in range(n)]
    sig='('+''.join(ps)+')'+T[rt]
    short=''.join(x[0] for x in [T[rt]]+ps).replace('[','L')
    assert strs[sh]==short,(strs[sh],short)
    return sig
protos=[P(i) for i in range(np_)]
M=[]
for i in range(nm):
    c,p,n=struct.unpack_from('<HHI',d,mo2+8*i);M.append(f'{T[c]}->{strs[n]}{protos[p]}')
print('\n'.join(M))
cl,af,sup,io,sf,an,cdo,sv=struct.unpack_from('<IIIIIIII',d,co)
print('class',T[cl],'extends',T[sup])
p=cdo;a,p=uleb(p);b,p=uleb(p);dmn,p=uleb(p);vmn,p=uleb(p)
idx=0
for kind,cnt in (('direct',dmn),('virtual',vmn)):
    idx=0
    for _ in range(cnt):
        df,p=uleb(p);idx+=df;acc,p=uleb(p);co_,p=uleb(p)
        rs,ins,outs,tr,dbg,n=struct.unpack_from('<HHHHII',d,co_)
        print(f'\n{kind} {M[idx]} acc={hex(acc)} regs={rs} ins={ins} outs={outs}')
        q=co_+16;e=q+2*n
        while q<e:
            u=struct.unpack_from('<H',d,q)[0];o=u&0xff;aa=u>>8
            if o in(0x6e,0x6f,0x70):
                m,regs=struct.unpack_from('<HH',d,q+2);A=aa>>4;r=[(regs>>(4*k))&15 for k in range(A)]
                print(' ',{0x6e:'invoke-virtual',0x6f:'invoke-super',0x70:'invoke-direct'}[o],r,M[m]);q+=6
            elif o==0x22:print('  new-instance v%d'%aa,T[struct.unpack_from('<H',d,q+2)[0]]);q+=4
            elif o==0x1a:print('  const-string v%d'%aa,repr(strs[struct.unpack_from('<H',d,q+2)[0]]));q+=4
            elif o==0x0c:print('  move-result-object v%d'%aa);q+=2
            elif o==0x12:print('  const/4 v%d, %d'%(aa&15,aa>>4));q+=2
            elif o==0x0e:print('  return-void');q+=2
            else:raise SystemExit('bad op %x'%o)
# map list
n=struct.unpack_from('<I',d,mo)[0];print('\nmap',[hex(struct.unpack_from('<HHII',d,mo+4+12*k)[0]) for k in range(n)])
