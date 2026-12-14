import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;
import javax.imageio.*;

/** Material baking happens once on the build host. The game still decodes one
 * opaque background per stage. Only permanent structures affect this pass. */
public final class SurfaceBake {
    static final int GRASS=0, SOIL=1, ROCK=2, METAL=3, SAND=4, WOOD=5, SEA=6;
    static final int[] avg={68,124,103,78,166,65,75};
    static BufferedImage study, old;
    static Path from, out;
    static int clamp(double x){return Math.max(0,Math.min(255,(int)(x+.5)));}
    static double sat(double x){return Math.min(1,Math.max(0,x));}
    static int rgb(double r,double g,double b){return clamp(r)<<16|clamp(g)<<8|clamp(b);}
    static int lum(int c){return ((c>>16&255)*54+(c>>8&255)*183+(c&255)*19)>>8;}
    static int reflect(int n,int w){int a=Math.floorMod(n,w*2);return a<w?a:2*w-1-a;}
    static int sample(int kind,int u,int v){
        var im=kind<4?study:old;
        int q=kind==SAND?1:kind==WOOD?3:kind;
        int w=im.getWidth()/2,h=im.getHeight()/2;
        return im.getRGB(w*(q%2)+10+reflect(u,w-20),h*(q/2)+10+reflect(v,h-20));
    }
    static int hash(int x,int y){
        int h=x*73856093^y*19349663;
        h=(h^(h>>>16))*0x7feb352d;
        return h^(h>>>15);
    }
    static double mix(double a,double b,double t){return a+(b-a)*t;}
    static double noise(int x,int y,int size){
        int a=x/size,b=y/size;
        double u=(double)(x%size)/size,v=(double)(y%size)/size;
        u=u*u*(3-2*u);v=v*v*(3-2*v);
        return mix(mix(hash(a,b)&255,hash(a+1,b)&255,u),
            mix(hash(a,b+1)&255,hash(a+1,b+1)&255,u),v)/127.5-1;
    }
    static int integer(String json,String field){
        var m=Pattern.compile("\""+field+"\"\\s*:\\s*(\\d+)").matcher(json);
        if(!m.find())throw new IllegalArgumentException(field);
        return Integer.parseInt(m.group(1));
    }
    record Board(int w,int h,int[] grid){
        boolean wall(int x,int y){return x>=0&&y>=0&&x<w&&y<h&&grid[y*w+x]==1;}
        static Board load(String json){
            var m=Pattern.compile("\"grid\"\\s*:\\s*\\[([0-9,\\s]+)\\]").matcher(json);
            if(!m.find())throw new IllegalArgumentException("grid");
            var b=new Board(integer(json,"gridW"),integer(json,"gridH"),
                Arrays.stream(m.group(1).split(",")).mapToInt(s->Integer.parseInt(s.strip())).toArray());
            if(b.w*b.h!=b.grid.length)throw new IllegalArgumentException("grid size");
            return b;
        }
        // Distances to a fixed neighbour. Ignore destructible cells entirely.
        double occlusion(int x,int y,int cell){
            int i=x/cell,j=y/cell;
            if(i>=w||j>=h||wall(i,j))return 0;
            double u=(x%cell+.5)/cell,v=(y%cell+.5)/cell;
            double s=0;
            if(j>0&&v<.42&&wall(i,j-1)) s+=.22*(1-v/.42)*(1-v/.42);
            if(i>0&&u<.28&&wall(i-1,j)) s+=.14*(1-u/.28)*(1-u/.28);
            if(u>.89&&wall(i+1,j)) s+=.07*(u-.89)/.11;
            if(v>.89&&wall(i,j+1)) s+=.07*(v-.89)/.11;
            return s;
        }
    }
    static int material(int id,int r,int g,int b,boolean wall){
        boolean island=id==37||id==38||id==40;
        if(island&&b>g+9&&b>r+15)return SEA;
        if(g>r*.96&&g>b*1.26&&g>26)return GRASS;
        return switch(id){
            case 0,1,2,19,36 -> wall?ROCK:SOIL;
            case 5,18,24,28,31,39 -> wall&&r>g*1.19?WOOD:ROCK;
            case 3,4,22,23,32 -> r>g*1.24&&g>b*1.18?WOOD:ROCK;
            case 6,7,8,9,20,21,27,35,37,38,40 -> !wall&&r>g*1.14?SOIL:ROCK;
            case 26,33 -> wall?ROCK:SAND;
            default -> METAL;
        };
    }
    static double falloff(int c){return sat((lum(c)-12)/44.0)*sat((242-lum(c))/58.0);}
    // Reduce repeated photographic noise, while retaining high-contrast painted details.
    static int bed(int[] pixels,int i,int w,int c,int reach){
        int sum=0,total=0;
        for(int dy=-reach;dy<=reach;dy+=reach)for(int dx=-reach;dx<=reach;dx+=reach){
            int delta=lum(pixels[i+dy*w+dx])-c;
            int weight=Math.max(0,78-Math.abs(delta));
            sum+=delta*weight; total+=weight;
        }
        return sum/total;
    }
    // Approximate a height gradient in the source material's own coordinates.
    // Top-left grazing light picks out grains and raised edges without moving the grid.
    static double detail(int kind,int u,int v,int t){
        int sx=kind==WOOD?4:2;
        int left=lum(sample(kind,u-sx,v-1)),right=lum(sample(kind,u+sx,v+1));
        int top=lum(sample(kind,u,v-2)),bottom=lum(sample(kind,u,v+2));
        double slope=(right-left)*.55+(bottom-top)*.45;
        double pit=(left+right+top+bottom)*.25-t;
        double spec=kind==METAL?Math.pow(sat(slope/66.),3)*18:0;
        double gain=switch(kind){
            case WOOD -> .24;
            case METAL -> .15;
            case SAND -> .21;
            case GRASS -> .19;
            default -> .32;
        };
        return Math.max(-21,Math.min(19,gain*(slope-.52*Math.max(0,pit))))+spec;
    }
    static int shade(int id,int x,int y,int d,int c,Board board,int[] source,int width,int height){
        int r=c>>16&255,g=c>>8&255,b=c&255;
        int l=lum(c);
        if(l<10||l>244)return c;
        boolean wall=board.wall(x/(16*d),y/(16*d));
        int kind=material(id,r,g,b,wall);
        int ax=x+id*311,ay=y+id*139;
        double broad=noise(ax,ay,192),patch=noise(ax,ay,69);
        if(kind==SEA){
            double q= Math.sin(.18*y+patch*3+Math.sin(.067*x+2*broad));
            double ripple=Math.sin(.41*y+.13*x+4*patch+1.8*q);
            double crest=Math.pow(sat(q+.18*ripple-.09),8)*sat(.5+patch)*20;
            crest+=3*ripple;
            return rgb(r+crest,g+crest+broad*9+q*3,b+crest+broad*13+q*4);
        }
        int u=ax+(int)(broad*20+patch*7),v=ay+(int)(noise(ay,ax,146)*15);
        if(kind==METAL){u=ax;v=ay;}
        int tex=sample(kind,u,v),t=lum(tex);
        int fine=lum(sample(kind,u+1,v+2));
        double relief=(t-avg[kind])*.75+.25*(t-fine);
        double amount=switch(kind){
            case GRASS -> .94;
            case SAND -> 1.08;
            case SOIL -> .87;
            case METAL -> .48;
            case WOOD -> .58;
            default -> .51;
        };
        double weight=falloff(c);
        // Keep inlaid metal, glints, enamel, fruit and markings legible.
        if(Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))>95)weight*=.32;
        if(kind==GRASS)weight*=sat((g-b-5)/34.0)*sat((g-.9*r)/24.0);
        double bounce=0;
        if(kind==METAL){
            double streak=sat(1-Math.abs(((x+2*y+id*61)%1220)-610)/254.);
            bounce=streak*streak*9-2;
        }
        double bedLight=0;
        if(id>=18 && x>=17 && y>=17 && x<width-17 && y<height-17){
            int i=y*width+x;
            double smoothing=kind==GRASS?.95:kind==SAND?.9:.61;
            bedLight=smoothing*(.23*bed(source,i,width,l,2)+.35*bed(source,i,width,l,6)+.42*bed(source,i,width,l,16));
            if(!wall && (kind==GRASS||kind==SAND)){
                // Subdue the old painted dirt patches and tile repeats in open lanes.
                double target=kind==SAND?179:95;
                bedLight+=(target-l-bedLight)*.54*sat((l-40)/55.)*sat((231-l)/34.);
            }
        }
        double light=bedLight+(amount*relief+detail(kind,u,v,t)+7*broad+patch*3+bounce)*weight;
        double contact=board.occlusion(x,y,16*d)*(id<18?.44:.85)*weight;
        double warm=kind==GRASS?9*broad+4*patch:kind==SOIL?4*patch:0;
        double k=1-contact;
        return rgb((r+light+warm)*k,(g+light+warm*.32)*k,(b+light-warm*.55+bounce*.3)*k);
    }
    static void save(BufferedImage im,Path file)throws IOException{
        Files.createDirectories(file.getParent());
        if(file.toString().endsWith(".png")){
            ImageIO.write(im,"png",file.toFile());return;
        }
        var writer=ImageIO.getImageWritersByFormatName("jpeg").next();
        try(var stream=ImageIO.createImageOutputStream(file.toFile())){
            writer.setOutput(stream);
            var param=writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(.966f);
            writer.write(null,new IIOImage(im,null,null),param);
        }finally{writer.dispose();}
    }
    static void level(int id)throws Exception{
        String key=String.format(Locale.ROOT,"lvl%03d",id);
        String base="levels/"+(id<18?"hd/":"battle/")+key;
        String path=base+(id<18?".png":".jpg");
        byte[] raw=Files.readAllBytes(from.resolve("levels/"+key+".json"));
        String fingerprint=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw));
        if(!fingerprint.equals(Files.readString(from.resolve(base+".sha256")).strip()))
            throw new IOException("Review map registration: "+key);
        String json=new String(raw,java.nio.charset.StandardCharsets.UTF_8);
        Board board=Board.load(json);
        // Keep stage 4's four-pixel gate correction on its exact measured grid.
        int d=id==3?4:6,w=integer(json,"width")*d,h=integer(json,"height")*d;
        if(w>4096||h>4096||w*h>8388608)throw new IOException("Raster budget: "+key);
        BufferedImage src=ImageIO.read(from.resolve(path).toFile());
        if(src.getWidth()*h!=src.getHeight()*w)throw new IOException("Aspect: "+key);
        BufferedImage dst=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(src,0,0,w,h,null);g.dispose();
        int[] data=((java.awt.image.DataBufferInt)dst.getRaster().getDataBuffer()).getData();
        int[] source=data.clone();
        for(int y=0,i=0;y<h;y++)for(int x=0;x<w;x++,i++)
            data[i]=shade(id,x,y,d,data[i],board,source,w,h);
        save(dst,out.resolve(path));
        System.out.println(key+" "+w+"x"+h);
    }
    // Repaint inside each original alpha mask. No widening of paths or new
    // collisions. The renderer picks the same variant after a block regrows.
    static void variants()throws IOException{
        for(String path:new String[]{"hd/lvl003/fieldstone-weathered","hd/lvl005/slate-shard",
                "hd/lvl000/brick-faithful","hd/lvl001/brick-faithful","hd/lvl010/steel-diamond",
                "battle/pewter","battle/brass","battle/garnet","battle/ochre","battle/split","battle/cedar"}){
            BufferedImage src=ImageIO.read(from.resolve("levels/"+path+".png").toFile());
            int w=src.getWidth();
            boolean slate=path.endsWith("slate-shard"),stone=path.endsWith("weathered");
            int mat=path.contains("cedar")?WOOD:stone||slate?ROCK:METAL;
            for(int k=0;k<4;k++){
                BufferedImage dst=new BufferedImage(w,w,BufferedImage.TYPE_INT_ARGB);
                int u0=73*k+41,v0=143*k+7;
                for(int y=0;y<w;y++)for(int x=0;x<w;x++){
                    int p=src.getRGB(x,y),a=p>>>24;
                    if(a==0)continue;
                    double u=(x+.5)/w,v=(y+.5)/w;
                    int t=lum(sample(mat,u0+x,v0+y));
                    int ridge=t-lum(sample(mat,u0+x+2,v0+y+1));
                    t+=Math.round(detail(mat,u0+x,v0+y,t));
                    double stain=noise(x+u0,y+v0,w/4);
                    double h=(t-avg[mat])*.65+.35*ridge;
                    double r=p>>16&255,g=p>>8&255,b=p&255;
                    if(slate){
                        // Sharpen only the slate opacity ramp, retaining the exact 50% contour.
                        a=clamp(127.5+3.4*(a-127.5));
                        // A continuous chipped bevel and laminated fracture planes.
                        double dx=u-.50,dy=v-.46;
                        double plane=Math.abs(dx)+Math.abs(dy)*.90+.015*stain;
                        double lip=1-sat(Math.abs(plane-.32)*48);
                        double lit=dx+.21*dy<0?1:.25;
                        double facet=(dy-.24*dx<-.055?19:-11)+(dy<-.24?13:0);
                        double crack=Math.abs(Math.sin(21*u-37*v+stain*.9));
                        double lamina=clamp(5+8*stain)*Math.max(0,1-6*crack);
                        double light=50+lit*57+facet+lip*39+h+stain*12-lamina;
                        light*=1-.39*sat((plane-.33)*8);
                        r=.29*r+.71*light*.87;g=.29*g+.71*light;b=.29*b+.71*light*1.15;
                    }else{
                        double l=(h*(stone?.64:.39)+stain*(stone?13:9))*falloff(p);
                        double moss=stone?sat((v-.55)*3)*sat((stain+.42)*1.5):0;
                        r+=l-moss*19;g+=l+moss*4;b+=l-moss*15;
                    }
                    dst.setRGB(x,y,a<<24|rgb(r,g,b));
                }
                save(dst,out.resolve("levels/"+path+"-"+k+".png"));
            }
        }
    }
    // Keep the authored key silhouette. A moving specular highlight follows
    // the six existing poses, using the same metal study as the walls.
    static void key()throws IOException{
        String path="anim/hd/arcade01/faithful-pickups/key.png";
        BufferedImage src=ImageIO.read(from.resolve(path).toFile());
        BufferedImage dst=new BufferedImage(768,128,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<128;y++)for(int x=0;x<768;x++){
            int c=src.getRGB(x,y),a=c>>>24,u=x%128;
            if(a==0)continue;
            int grain=lum(sample(METAL,u+64,y+80));double t=grain-avg[METAL];
            double q=u+.62*y;
            double glint=Math.exp(-Math.pow((q-15-36*(x/128))/13.,2));
            double groove=Math.exp(-Math.pow((u+y-134)/2.,2))*sat((u-49)/6.)*sat((94-u)/5.);
            double l=.34*t+detail(METAL,u+64,y+80,grain)*.42+glint*48-35*groove;
            dst.setRGB(x,y,a<<24|rgb((c>>16&255)+l,(c>>8&255)+l,(c&255)+l+glint*49));
        }
        save(dst,out.resolve(path));
    }
    public static void main(String[] args)throws Exception{
        from=Path.of(args[0]);out=Path.of(args[1]);
        study=ImageIO.read(new File(args[2],"field-study.png"));
        old=ImageIO.read(new File(args[2],"surfaces.png"));
        ImageIO.setUseCache(false);
        if(args.length==3){
            try(var files=Files.walk(from)){
                for(Path p:files.filter(Files::isRegularFile).toList()){
                    Path q=out.resolve(from.relativize(p));
                    Files.createDirectories(q.getParent());
                    Files.copy(p,q,StandardCopyOption.REPLACE_EXISTING);
                }
            }
            key();
            for(int i=0;i<41;i++)level(i);
            variants();
        }else if(args[3].equals("props")){
            variants();
        }else for(int i=3;i<args.length;i++)level(Integer.parseInt(args[i]));
    }
}
