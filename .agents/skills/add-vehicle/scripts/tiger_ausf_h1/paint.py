"""Paint of the Tiger by position in metres: six schemes from early to summer 1943."""
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

from model import *
from vehicle_kit import fbm, noise, pack, paint

W = 512
H = pack(parts, W)
H = -(-H//16)*16
A = lambda *c:np.array(c, float)
YEL, GRN, BRN, GRY, T80, T70 = A(174, 154, 106), A(84, 92, 64), A(92, 62, 46), A(76, 82, 86), A(160, 132, 84), A(124, 112, 80)
# scheme: turret number, its colour, its outline, dust, how much of it
SCHEME = {
    'tropen': ('131', (150, 38, 32), (214, 208, 190), (190, 164, 116), .55),
    'grey': ('100', None, (206, 206, 200), (112, 100, 82), .45),
    'winter': ('123', (28, 28, 30), (206, 206, 200), (104, 94, 80), .40),
    'yellow': ('231', (28, 28, 30), (214, 208, 190), (160, 138, 100), .45),
    'kursk': ('321', (28, 28, 30), (214, 208, 190), (148, 122, 88), .50),
    'green': ('112', (28, 28, 30), (214, 208, 190), (140, 120, 86), .45),
}
def mix(a, b, t):
    t = np.clip(t, 0, 1)[..., None]
    return a*(1-t)+np.array(b, float)*t
ramp = lambda v, a, k:np.clip((v-a)*k+.5, 0, 1)
def text(t):
    F = ImageFont.truetype('C:/Windows/Fonts/bahnschrift.ttf', 150)
    F.set_variation_by_axes([600, 85])
    im = Image.new('L', (380, 200))
    ImageDraw.Draw(im).text((190, 100), t, 255, F, anchor='mm')
    a = im.filter(ImageFilter.MaxFilter(13))
    return np.array(im)/255., np.array(a)/255.
TXT = {k:text(v[0]) for k, v in SCHEME.items()}
def number(C, name, u, v, h, on):
    """u,v from the middle of the number in metres, v up; h = height of its field"""
    f, o = TXT[name]
    k = 200/h
    i = (100-v*k).astype(int)
    j = (190+u*k).astype(int)
    ok = (i>=0)&(i<200)&(j>=0)&(j<380)&on
    i, j = i.clip(0, 199), j.clip(0, 379)
    fill, line = SCHEME[name][1:3]
    C = mix(C, line, np.where(ok, o[i, j]*(1-f[i, j])if fill is None else o[i, j], 0)*.95)
    return C if fill is None else mix(C, fill, np.where(ok, f[i, j], 0))
def cross(C, u, v, s, on, thin=False):
    a, b = np.abs(u)/s, np.abs(v)/s
    arm = lambda w, l:((a<w)&(b<l))|((b<w)&(a<l))
    C = mix(C, (212, 208, 196), (arm(.30, 1)&on)*1.)
    return mix(C, (26, 26, 28), (arm(.17, 1)&on)*1.)
def base(name, M):
    x, y, z = M[..., 0], M[..., 1], M[..., 2]
    q = M+np.stack([y*.55, x*0, x*0], -1)
    n1 = noise(q*A(1, .8, 1)+3.1, 1.25)+.22*noise(M+9, 4.5)
    n2 = noise(q*A(1, .8, 1)+41.7, 1.35)+.22*noise(M+19, 4.5)
    o = np.ones(M.shape)
    if name=='tropen':
        return mix(o*T80, T70, ramp(n1, .70, 9))
    if name in ('grey', 'winter'):
        return o*GRY
    if name=='yellow':
        return o*YEL
    if name=='green':
        return mix(o*YEL, GRN, ramp(n1, .67, 9))
    return mix(mix(o*YEL, GRN, ramp(n1, .70, 10)), BRN, ramp(n2, .74, 10))
STEELS = dict(steel=(80, 76, 70), gun=(50, 49, 50), tool=None, rod=(40, 40, 42))
def lines(C, d, w=.016, k=.55):
    return mix(C, C*.5, (np.abs(d)<w)*k*1.7)
def bolts(C, u, v, su, sv, r=.016):
    """rows of bolt heads: su, sv spacing; light above, shadow below"""
    a = (u+su/2)%su-su/2
    b = (v+sv/2)%sv-sv/2 if sv else v
    d = np.hypot(a, b)
    return mix(mix(C, C*1.30, (d<r)*.9), C*.55, ((np.hypot(a, b+r*1.1)<r)&(d>=r))*.8)
def fn(name):
    dust = A(*SCHEME[name][3])
    amount = SCHEME[name][4]
    white = name.endswith('winter')
    def f(p, X, N, e):
        M = X/U-A(0, G/U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        mt = p.mat
        o = np.ones(X.shape)
        e = e/U
        px = .0156
        ny, nx, nz = N[1], N[0], N[2]
        hv = np.hypot(nx, nz)
        wheel = p.sec.endswith('WheelModels')
        link = p.sec=='fancyTrackModel'
        grain = (np.floor(X*4+.01)*A(12.9898, 78.233, 37.719)).sum(-1)
        grain = np.modf(np.abs(np.sin(grain)*43758.5453))[0]-.5
        disc_ = hasattr(p, 'cen')
        flat = False
        if disc_:
            D = X-p.cen
            h = D@p.axis
            Rv = D-h[..., None]*p.axis
            r = np.sqrt((Rv**2).sum(-1))/U
            flat = abs(N@p.axis)>.8
            rim = np.where(flat, p.rad/U-r, 9.)
            u0 = np.cross(p.axis, (0, 1, 0.) if abs(p.axis[1])<.9 else (1, 0, 0.))
            u0/=np.linalg.norm(u0)
            v0 = np.cross(u0, p.axis)
            th = np.arctan2(Rv@v0, Rv@u0)
        up = max(ny, 0)
        if mt=='hole':
            return o*A(16, 16, 17)*(1+.3*grain[..., None])
        if mt in STEELS and STEELS[mt]:
            C = o*STEELS[mt]*(1+.12*grain+.25*(e<px)*1.+.2*(fbm(X, .5)-.5))[..., None]
            C = mix(C, (104, 74, 54), np.clip((fbm(X+31, .45)-.60)*6, 0, 1)*.6)
            return mix(C, (200, 204, 208), (white and up>.7)*np.clip((fbm(X+4, .3)-.5)*4, 0, 1)) if mt!='gun' else C
        if mt=='wood':
            g = noise(X*A(.25, 2, 2) if abs(np.ptp(p.P[:, 0]))>abs(np.ptp(p.P[:, 2])) else X*A(2, 2, .25), 1.6)
            return o*A(146, 108, 66)*(.78+.42*g+.08*grain)[..., None]
        if mt=='block':
            g = noise(X*A(.35, 2, 2), 1.3)
            C = o*A(136, 102, 64)*(.72+.5*g+.08*grain)[..., None]
            return lines(C, z-.385, .008)
        if mt=='cable':
            t = np.sin((X@A(1., 2.4, 2.4))*3.1)
            return o*A(84, 80, 72)*(.86+.22*t+.12*grain)[..., None]
        if mt=='eye':
            return o*A(66, 64, 62)*(1+.3*(e<px)+.14*grain)[..., None]
        if mt=='hose':
            t = np.sin(X[..., 0]*5.2+X[..., 2]*1.)
            return o*A(56, 54, 50)*(.88+.2*t+.1*grain)[..., None]
        if mt=='lamp2':
            return o*(A(58, 74, 92) if flat else A(70, 74, 78))*(1+.12*grain)[..., None]
        if mt=='exhaust':
            C = mix(o*A(104, 72, 54), (66, 50, 44), np.clip((fbm(X, .35)-.45)*4, 0, 1))
            C = C*(1+.18*grain)[..., None]
            return mix(C, (20, 18, 18), (ny>.8)*(e>.02)*.9)
        if mt=='dark':
            return o*A(44, 40, 36)*(1+.15*grain)[..., None]
        if link:
            C = o*A(78, 72, 66)*(.86+.3*fbm(X+7, .9)+.16*grain)[..., None]
            C = mix(C, (96, 70, 54), np.clip((fbm(X+51, .5)-.52)*5, 0, 1)*.55)
            C = mix(C, dust, np.clip((fbm(X+91, .6)-.40)*3, 0, 1)*amount*.8)
            if mt=='horn':
                return mix(C, (150, 148, 144), np.clip((-X[..., 1]-1.2), 0, 1)*.6)
            # the web is worn bright
            if ny>.8:
                C = mix(C, (142, 140, 136), (np.abs(X[..., 0])<.42)*np.clip(.35+.8*noise(X+5, .8), 0, 1)*.9)
                C = mix(C, C*.5, (np.abs(np.abs(X[..., 2])-2.1)<.35)*.8)
            elif ny<-.8:
                C = mix(C, C*.45, ((np.abs(X[..., 0])<.35)&(np.abs(np.abs(X[..., 2])-1.6)<.9))*.8)
                C = mix(C, (136, 132, 126), ((np.abs(X[..., 2]-1.7)<.8)|(X[..., 2]<-1.4))*.35)
            else:
                C = C*.72
            return C
        # ---------------- painted steel
        C = base(name, M)
        C = C*(1+.13*(fbm(X+13, .10)-.5)*2+.05*grain)[..., None]
        # rain streaks
        if hv>.5:
            C = C*(1-.13*np.clip((noise(X*A(1.5, .10, 1.5)+3, 1.)-.52)*4, 0, 1))[..., None]
        else:
            C = C*(1+.05*(noise(X+3, .5)-.5))[..., None]
        # white wash, brushed on and rubbed off
        paintE = C
        if white and not (mt in ('tyre', 'tyre2', 'drum', 'sprocket', 'idler', 'brake', 'steelwheel', 'steelwheel2', 'idler2') ):
            a = .95-.18*np.clip((noise(X*A(.5, 1.3, .5)+3, 1.)-.55)*4, 0, 1)
            a -= .80*np.clip((noise(X*A(.5, 1, .5)+29, .20)-.63)*7, 0, 1)
            a -= .75*(e<.035)*np.clip((fbm(X+17, .35)-.44)*6, 0, 1)
            a -= .6*np.clip((noise(X+71, .9)-.84)*12, 0, 1)
            a -= .7*np.clip(1.25-y, 0, 1)*np.clip(fbm(X+5, .3)*2.2-.3, 0, 1)
            if ny>.7:
                a -= .6*np.clip((fbm(X+43, .16)-.52)*7, 0, 1)
            C = mix(C, o*A(206, 207, 202)*(.95+.08*fbm(X+51, .3)+.05*grain)[..., None], a)
        # ---------------- details
        seam = True
        if disc_:
            seam = False
            C = mix(C, C*1.22, (np.abs(rim-px*.6)<px*.7)*.9)
        if getattr(p, 'tw', 0):
            seam = False
        if p.sec in ('turretModel',) and getattr(p, 'tw', 0):
            rr_ = np.hypot(x, z)
            if ny>.8:
                d = np.where(x<.325, rr-rr_, 9.)
                C = lines(C, d-.085, .012)
                C = mix(C, C*1.2, (d<.02)*.8)
                C = bolts(C, np.where(x<.2, np.arctan2(z, -x)*1.1, 9), d-.05, .23, 0, .013)
                C = lines(C, x-.325, .012)
                C = lines(C, np.where((np.abs(x+.18)<.30)&(np.abs(z-.65)<.34), np.maximum(np.abs(x+.18)-.28, np.abs(z-.65)-.30), 9.), .010)
            elif hv>.5 and nx<.8:
                s_ = 1 if nz>0 else -1
                on = np.full(x.shape, abs(nz)>.35)
                C = mix(C, C*1.16, (y>R-px*1.2)*.8)
                C = C*(1-.18*np.clip((B+.10-y)/.10, 0, 1))[..., None]
                C = number(C, name, s_*(x-.17), y-2.20, .52, on)
        if mt=='cupola' and hv>.5:
            t = np.degrees(th)%72
            C = mix(C, (18, 18, 20), ((np.abs(t-36)<9.5)&(np.abs(y-2.795)<.022))*1.)
            C = mix(C, C*1.25, ((np.abs(t-36)<11.5)&(np.abs(y-2.795)<.040)&~((np.abs(t-36)<9.5)&(np.abs(y-2.795)<.022)))*.9)
            C = lines(C, y-2.665, .012)
            C = C*(1-.2*np.clip((2.68-y)/.08, 0, 1))[..., None]
        if mt=='cupola' and ny>.8:
            C = lines(C, r-.335, .012)
            C = bolts(C, th*.37, r-.37, .29, 0, .014)
        if mt=='lid':
            if disc_ and flat:
                C = lines(C, r-.25, .010)
                C = bolts(C, th*.285, r-.285, .255, 0, .013)
                C = mix(C, C*.6, ((np.abs(r-.06)<.012))*.9)
            elif disc_:
                C = C*.86
        if mt=='slit' and abs(nz)>.5:
            C = mix(C, (16, 16, 18), ((np.abs(y-2.28)<.016)&(np.abs(x-.765)<.055))*1.)
        if mt=='hatch' and disc_ and flat:
            C = lines(C, r-.225, .010)
            C = bolts(C, th*.18, r-.18, .283, 0, .014)
        if p.note=='Pistol port' and flat:
            C = mix(C, (20, 20, 22), (r<.032)*1.)
            C = lines(C, r-.075, .009)
        if mt=='sight' and nx>.5:
            for q in (-.42, -.54):
                C = mix(C, (16, 18, 22), (np.hypot(z-q, y-TY-.075)<.028)*1.)
                C = mix(C, C*1.25, (np.abs(np.hypot(z-q, y-TY-.075)-.040)<.010)*.9)
        if mt=='cast':
            C = C*(.95+.14*(noise(X+3, 1.3)-.5))[..., None]
        if mt=='brake':
            C = mix(C, (38, 35, 33), np.clip((fbm(X+9, .7)-.30)*2.6, 0, 1)*(.75 if x.mean()>4.85 else .35))
            if disc_ and nx>.8:
                C = mix(C, (12, 12, 12), (r<.050)*1.)
                C = mix(C, (120, 116, 108), (np.abs(r-.060)<.010)*.8)
        if p.note=='8.8 cm KwK 36 L/56' and hv>.1:
            C = mix(C, C*.62, (np.abs(x-3.62)<.012)*.9)
        if mt=='filter':
            if not disc_:
                C = lines(C, y-1.615, .010)
            elif not flat:
                C = lines(C, y-1.66, .010)
                C = lines(C, y-1.90, .010)
                C = C*(1-.10*np.abs(np.sin(th*2)))[..., None]
            else:
                C = lines(C, r-.09, .012)
        if mt=='shroud':
            if ny>.8:
                C = mix(C, (22, 20, 20), 1.*o[..., 0])
            elif hv>.5:
                C = lines(C, y-1.35, .010)
                C = lines(C, y-1.80, .010)
                C = bolts(C, z-.377*np.sign(z), y-1.55, .15, .40, .013)
                C = mix(C, (70, 48, 40), np.clip((y-1.80)*2.2, 0, 1)*np.clip(fbm(X+2, .4)*2-.5, 0, 1)*.8)
        if mt=='bin' and e.size:
            C = lines(C, np.minimum(np.abs(y-2.06), 9), .006, .4)
            if nx<-.5:
                C = mix(C, C*.62, ((np.abs(np.abs(z)-.40)<.035)&(np.abs(y-2.42)<.045))*.9)
        if mt=='binlid' and ny>.8:
            C = lines(C, np.abs(z)-.62, .008)
        if mt=='guard':
            for q in (1.05, -.17, -1.39):
                C = lines(C, x-q, .012)
            if ny>.5:
                C = bolts(C, x-.05, np.abs(z)-1.60, .305, 0, .014)
                C = C*(1-.22*np.clip((1.585-np.abs(z))/.03, 0, 1))[..., None]
        if mt=='paint' and p.note=='Superstructure' or p.note=='Superstructure':
            if ny>.8:
                a = np.abs(z)
                C = lines(C, x-1.27, .012)
                C = lines(C, x+1.22, .012)
                C = lines(C, np.where(x<-1.22, a-.54, 9.), .012)
                C = lines(C, np.where(x>1.27, a-.40, 9), .010)
                C = lines(C, a-1.50, .010)
                C = bolts(C, x-.1, a-1.53, .30, 0, .014)
                C = bolts(C, x-1.20, z, 9., .30, .014)
                C = bolts(C, x+1.15, z, 9., .30, .014)
                # shadow under the turret
                d = np.hypot(x, z)
                C = C*(1-.35*np.clip((1.24-d)/.10, 0, 1))[..., None]
                for s, q in ((1, .86), (-1, -.86)):
                    C = C*(1-.3*np.clip((.31-np.hypot(x-1.63, z-q))/.05, 0, 1))[..., None]
            elif abs(nz)>.8:
                s_ = np.sign(nz)
                C = lines(C, x-2.13-.09*(np.floor(y/.09)%2), .012)
                C = lines(C, x+2.66, .012)
                C = cross(C, x-.35, y-(1.625 if s_>0 else 1.588), .125 if s_>0 else .098, np.full(x.shape, True))
                C = C*(1-.25*np.clip((1.52-y-(-x*.032))/.07, 0, 1))[..., None]
                C = bolts(C, x-.1, y-1.505-.031*x, .24, 0, .012)
            elif nx>.5:
                C = lines(C, np.abs(z)-1.48, .012)
                C = bolts(C, z-.54, y-1.60, .46, .18, .016)
                C = C*(1-.3*np.clip((1.50-y)/.07, 0, 1))[..., None]
            elif nx<-.5:
                C = lines(C, np.abs(z)-1.47, .012)
                C = C*(1-.2*np.clip((y-1.74)/.05, 0, 1))[..., None]
        if p.note=='Nose':
            if nx>.3 and ny<.5:
                C = lines(C, np.abs(z)-.86, .012)
                C = bolts(C, z, y-1.19, .30, 0, .018)
                C = bolts(C, z, y-.74, .30, 0, .018)
            elif ny>.8:
                C = lines(C, np.abs(z)-.87, .012)
                C = lines(C, x-2.36, .012)
                C = lines(C, x-3.03, .012)
        if p.sec=='bodyModel' and nx<-.8 and p.mat=='paint' and y.min()<1.5:
            C = lines(C, np.abs(z)-.88, .012)
            C = bolts(C, z, y-.98, .22, 0, .015)
        if p.note=='Engine deck' and ny>.8:
            C = lines(C, x+1.38, .010)
            C = lines(C, np.abs(z)-.47, .010)
            C = bolts(C, x+1.6, np.abs(z)-.495, .22, 0, .013)
            C = lines(C, x+2.28, .010)
        if p.note=='Ventilator' and disc_ and flat:
            C = mix(C, C*.4, ((np.abs(np.sin(th*4))<.35)&(r>.05)&(r<.12))*.85)
        if mt=='tool':
            C = lines(C, x-1.33, .012)
        if getattr(p, 'lens', 0) and nx>.8:
            C = mix(o*A(196, 200, 192)*(.9+.2*np.clip((y-1.93)*8, 0, 1))[..., None], C, (r>.072)*1.)
        # ---------------- running gear
        if wheel and disc_:
            rub = o*A(58, 56, 54)*(.92+.16*fbm(X, .7)+.12*grain)[..., None]
            if mt in ('tyre', 'tyre2', 'drum'):
                if flat:
                    # a dish: light falls on its lower half
                    lit = 1-.26*np.clip(Rv@A(0, 1, 0)/U/.30, -1, 1)*np.clip((r-.10)/.1, 0, 1)
                    C = C*(lit*(.80+.20*np.clip((r-.10)/.2, 0, 1)))[..., None]
                    C = mix(C, C*1.2, (np.abs(r-.312)<.016)*.9)
                    C = mix(C, C*.45, (np.abs(r-.334)<.012)*1.)
                    C = bolts(C, th*.290, r-.290, .290*2*np.pi/18, 0, .013)
                    C = mix(C, C*1.18, (r<.128)*1.)
                    C = mix(C, C*.55, (np.abs(r-.134)<.010)*1.)
                    C = bolts(C, th*.098, r-.098, .098*2*np.pi/6, 0, .015)
                    C = mix(C, (24, 23, 22), (r<.062)*1.)
                    C = mix(C, base(name, M)*.72, (r<.034)*1.)
                    C = mix(C, rub, (r>.338)*1.)
                    C = mix(C, rub*.72, (np.abs(r-.372)<.007)*.8)
                else:
                    C = rub
                if mt=='drum':
                    C = C*.62
            if mt=='sprocket':
                if flat:
                    C = mix(C, (24, 22, 20), ((r>.375)&(np.abs(((th/(2*np.pi)*20)%1)-.5)<.24))*.9)
                    C = mix(C, (140, 136, 130), ((r>.375)&(np.abs(((th/(2*np.pi)*20)%1)-.5)>=.24))*.45)
                    C = mix(C, C*.5, (np.abs(r-.360)<.010)*.9)
                    C = bolts(C, th*.325, r-.325, .325*2*np.pi/16, 0, .016)
                    C = C*np.where(r<.29, .74, 1)[..., None]
                else:
                    C = mix(o*A(66, 62, 58), (24, 22, 20), (np.abs(((th/(2*np.pi)*20)%1)-.5)<.24)*.9)
            if mt=='hub2' and flat:
                C = bolts(C, th*.12, r-.12, .12*2*np.pi/8, 0, .016)
                C = mix(C, C*.6, (np.abs(r-.065)<.010)*1.)
            if mt=='idler':
                if flat:
                    C = mix(C, (30, 27, 24), ((r>.145)&(r<.265)&(np.abs(((th/(2*np.pi)*8)%1)-.5)<.36))*.92)
                    C = mix(C, C*1.2, (np.abs(r-.28)<.012)*.8)
                    C = mix(C, (120, 116, 110), (r>.325)*.4)
                else:
                    C = C*.7
            if mt=='hub' and flat:
                C = bolts(C, th*.06, r-.06, .06*2*np.pi/6, 0, .012)
        # ---------------- wear at the borders of a plate, dust, grime
        if seam and max(p.w, p.h, p.d)>4:
            k = np.clip((fbm(X+61, .35)-.36)*4, 0, 1)
            C = mix(C, C*1.20, (e<px)*(.35+.65*k))
            C = mix(C, C*.80, ((e>=px)&(e<2.2*px))*.5)
            C = mix(C, (70, 66, 62), (e<px)*np.clip((noise(X+23, .8)-.80)*12, 0, 1)*.9)
        if not wheel:
            low = np.clip((1.55-y)/.9, 0, 1)
            C = C*(1-.20*low)[..., None]
            C = mix(C, dust, np.clip(fbm(X+37, .22)*1.6-.45, 0, 1)*(low*1.1+.22*(ny>.7))*amount)
            if ny<-.5:
                C = C*.62
            if ny>.8:
                C = mix(C, C*.82, np.clip((.05-e)/.05, 0, 1)*np.clip(fbm(X+77, .5)*2-.6, 0, 1)*.6)
            if p.sec=='bodyModel' and abs(nz)>.8 and y.max()<1.45 and abs(z.mean())<1.0:
                C = C*.55
        else:
            C = mix(C, dust, np.clip(fbm(X+37, .30)*1.7-.42, 0, 1)*amount*1.05)
        return C
    def g(p, X, N, e):
        if p.mat=='grille':
            M = X/U
            q = p.mat
            p.mat = 'bin'
            n = p.note
            p.note = ''
            C = f(p, X, N, e)
            p.mat = q
            p.note = n
            if N[1]>.8:
                a = M[..., 0]
                w = (np.abs((a/.075)%1-.5)<.27)
                inn = e/U>.05
                C = mix(C, (26, 25, 24), (w&inn)*.95)
                C = mix(C, base(name, M)*.95, (inn&(np.abs((M[..., 2]/.245)%1-.5)<.045))*.9)
            return C
        return f(p, X, N, e)
    return g
def skin(name):
    return paint(parts, W, H, fn(name))
