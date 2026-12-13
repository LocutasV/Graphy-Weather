# Generates the extra weather / moon / wind icons (app/src/main/res/drawable-nodpi) and AfIconSets.java.
# Usage, from the repository root:
#   npm install @meteocons/svg-static @material-symbols/svg-400   (in a separate folder)
#   python3 tools/gen_icons.py /path/to/node_modules
# Needs rsvg-convert and Pillow.
import re, subprocess, io, os, sys
from PIL import Image
NM=(sys.argv[1] if len(sys.argv)>1 else 'node_modules')+'/'
ROOT=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT=ROOT+'/app/src/main/res/drawable-nodpi/'
JAVA=ROOT+'/app/src/main/java/net/gitsaibot/af/AfIconSets.java'
CODES=[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,40,41,42,43,44,45,46,47,48,49,50]
# code -> (day, night)
MC={
 1:('clear-day','clear-night'), 2:('mostly-clear-day','mostly-clear-night'), 3:('partly-cloudy-day','partly-cloudy-night'),
 4:('cloudy','cloudy'), 5:('partly-cloudy-day-rain','partly-cloudy-night-rain'),
 6:('thunderstorms-day-rain','thunderstorms-night-rain'), 7:('partly-cloudy-day-sleet','partly-cloudy-night-sleet'),
 8:('partly-cloudy-day-snow','partly-cloudy-night-snow'), 9:('rain','rain'), 10:('extreme-rain','extreme-rain'),
 11:('thunderstorms-extreme-rain','thunderstorms-extreme-rain'), 12:('sleet','sleet'), 13:('snow','snow'),
 14:('thunderstorms-snow','thunderstorms-snow'), 15:('fog','fog'),
 20:('thunderstorms-day-sleet','thunderstorms-night-sleet'), 21:('thunderstorms-day-snow','thunderstorms-night-snow'),
 22:('thunderstorms-rain','thunderstorms-rain'), 23:('thunderstorms-sleet','thunderstorms-sleet'),
 24:('thunderstorms-day-rain','thunderstorms-night-rain'), 25:('thunderstorms-extreme-day-rain','thunderstorms-extreme-night-rain'),
 26:('thunderstorms-day-sleet','thunderstorms-night-sleet'), 27:('thunderstorms-extreme-day-sleet','thunderstorms-extreme-night-sleet'),
 28:('thunderstorms-day-snow','thunderstorms-night-snow'), 29:('thunderstorms-extreme-day-snow','thunderstorms-extreme-night-snow'),
 30:('thunderstorms-drizzle','thunderstorms-drizzle'), 31:('thunderstorms-sleet','thunderstorms-sleet'),
 32:('thunderstorms-extreme-sleet','thunderstorms-extreme-sleet'), 33:('thunderstorms-snow','thunderstorms-snow'),
 34:('thunderstorms-extreme-snow','thunderstorms-extreme-snow'),
 40:('partly-cloudy-day-drizzle','partly-cloudy-night-drizzle'), 41:('extreme-day-rain','extreme-night-rain'),
 42:('partly-cloudy-day-sleet','partly-cloudy-night-sleet'), 43:('extreme-day-sleet','extreme-night-sleet'),
 44:('partly-cloudy-day-snow','partly-cloudy-night-snow'), 45:('extreme-day-snow','extreme-night-snow'),
 46:('drizzle','drizzle'), 47:('sleet','sleet'), 48:('extreme-sleet','extreme-sleet'), 49:('snow','snow'), 50:('extreme-snow','extreme-snow'),
}
def ms(d,n=None): return (d, n or d)
MS={
 1:ms('sunny','bedtime'), 2:ms('partly_cloudy_day','partly_cloudy_night'), 3:ms('partly_cloudy_day','partly_cloudy_night'),
 4:ms('cloud'), 5:ms('rainy'), 6:ms('thunderstorm'), 7:ms('weather_mix'), 8:ms('sunny_snowing','weather_snowy'),
 9:ms('rainy'), 10:ms('rainy_heavy'), 11:ms('thunderstorm'), 12:ms('weather_mix'), 13:ms('weather_snowy'),
 14:ms('thunderstorm'), 15:ms('foggy'),
}
for c in [20,21,22,23,24,25,26,27,28,29,30,31,32,33,34]: MS[c]=ms('thunderstorm')
MS.update({40:ms('rainy_light'),41:ms('rainy_heavy'),42:ms('weather_mix'),43:ms('weather_mix'),44:ms('sunny_snowing','weather_snowy'),
 45:ms('snowing_heavy'),46:ms('rainy_light'),47:ms('weather_mix'),48:ms('weather_mix'),49:ms('weather_snowy'),50:ms('snowing_heavy')})
SETS=[('mc','METEOCONS',NM+'@meteocons/svg-static/monochrome/',MC,True),('ms','MATERIAL',NM+'@material-symbols/svg-400/rounded/',MS,True),
      ('mf','METEOCONS_FLAT',NM+'@meteocons/svg-static/flat/',MC,False),('ml','METEOCONS_LINE',NM+'@meteocons/svg-static/line/',MC,False)]
R=384; SIZE=96
def raster(path, mono=True):
    s=open(path).read()
    if mono: s=s.replace('currentColor','#FFFFFF')
    tag=re.search(r'<svg\b[^>]*>',s).group(0)
    if mono and 'fill=' not in tag: s=s.replace(tag,tag[:-1]+' fill="#FFFFFF">',1)
    png=subprocess.run(['rsvg-convert','-w',str(R),'-h',str(R)],input=s.encode(),capture_output=True,check=True).stdout
    im=Image.open(io.BytesIO(png)).convert('RGBA')
    if not mono: return im
    # monochrome: keep alpha only, pure white
    a=im.getchannel('A'); w=Image.new('RGBA',im.size,(255,255,255,0)); w.putalpha(a); return w
java=['package net.gitsaibot.af;','','/** Extra weather icon sets, generated from SVG (monochrome ones are tinted when drawn). Index = MET Norway symbol code - 1. */','public final class AfIconSets {','','\tprivate AfIconSets() { }','']
os.makedirs(OUT,exist_ok=True)
for prefix,NAME,base,mapping,mono in SETS:
    names=sorted({n for c in CODES for n in mapping[c]})
    for n in names:
        assert os.path.exists(base+n+'.svg'), (prefix,n)
    ims={n:raster(base+n+'.svg',mono) for n in names}
    # same crop for the whole set so icons keep their relative sizes
    boxes=[im.getbbox() for im in ims.values()]
    x0=min(b[0] for b in boxes); y0=min(b[1] for b in boxes); x1=max(b[2] for b in boxes); y1=max(b[3] for b in boxes)
    side=max(x1-x0,y1-y0); cx=(x0+x1)/2; cy=(y0+y1)/2
    box=(int(cx-side/2),int(cy-side/2),int(cx+side/2),int(cy+side/2))
    for n,im in ims.items():
        out=im.crop(box).resize((SIZE,SIZE),Image.LANCZOS)
        out.save(OUT+'icon_%s_%s.webp'%(prefix,n.replace('-','_')),'WEBP',lossless=True)
    for part,idx in (('DAY',0),('NIGHT',1)):
        java.append('\tpublic static final int[] %s_%s = {'%(NAME,part))
        for code in range(1,51):
            if code in mapping:
                java.append('\t\tR.drawable.icon_%s_%s, // %d'%(prefix,mapping[code][idx].replace('-','_'),code))
            else:
                java.append('\t\t0, // %d placeholder'%code)
        java.append('\t};'); java.append('')
    print(prefix,len(names),'icons, crop',box)
# Moon phases, order: new, waxing crescent, first quarter, waxing gibbous, full, waning gibbous, last quarter, waning crescent
MOONS=['moon-new','moon-waxing-crescent','moon-first-quarter','moon-waxing-gibbous','moon-full','moon-waning-gibbous','moon-last-quarter','moon-waning-crescent']
for prefix,NAME,sub,mono in [('mc','METEOCONS','monochrome',True),('mf','METEOCONS_FLAT','flat',False),('ml','METEOCONS_LINE','line',False)]:
    base=NM+'@meteocons/svg-static/'+sub+'/'
    ims={n:raster(base+n+'.svg',mono) for n in MOONS}
    boxes=[im.getbbox() for im in ims.values()]
    x0=min(b[0] for b in boxes); y0=min(b[1] for b in boxes); x1=max(b[2] for b in boxes); y1=max(b[3] for b in boxes)
    side=max(x1-x0,y1-y0); cx=(x0+x1)/2; cy=(y0+y1)/2
    box=(int(cx-side/2),int(cy-side/2),int(cx+side/2),int(cy+side/2))
    for n,im in ims.items():
        im.crop(box).resize((64,64),Image.LANCZOS).save(OUT+'icon_%s_%s.webp'%(prefix,n.replace('-','_')),'WEBP',lossless=True)
    java.append('\tpublic static final int[] %s_MOON = {'%NAME)
    for n in MOONS: java.append('\t\tR.drawable.icon_%s_%s,'%(prefix,n.replace('-','_')))
    java.append('\t};'); java.append('')
# Wind icon for the top line (Material Symbols "air"), tinted with the text color when drawn
im=raster(NM+'@material-symbols/svg-400/rounded/air.svg',True)
b=im.getbbox(); side=max(b[2]-b[0],b[3]-b[1]); cx=(b[0]+b[2])/2; cy=(b[1]+b[3])/2
im.crop((int(cx-side/2),int(cy-side/2),int(cx+side/2),int(cy+side/2))).resize((64,64),Image.LANCZOS).save(OUT+'icon_top_wind.webp','WEBP',lossless=True)
java.append('}')
open(JAVA,'w').write('\n'.join(java)+'\n')
