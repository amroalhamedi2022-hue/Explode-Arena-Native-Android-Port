import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.imageio.IIOImage;
import javax.imageio.ImageWriteParam;

/** Preserve scenery, shorelines and collision registration. Material coordinates are
 * continuous in world space, including across original eight-pixel tile boundaries. */
public class BattleTerrain {
    static int clamp(double v) { return (int)Math.max(0, Math.min(255, v+.5)); }
    static int rgb(double r,double g,double b){return clamp(r)<<16|clamp(g)<<8|clamp(b);}
    static double luma(int c){return .25*(c>>16&255)+.65*(c>>8&255)+.10*(c&255);}
    static int mirror(int p,int size){ int a=Math.floorMod(p,2*size);return a<size?a:2*size-a-1; }
    static BufferedImage atlas;
    static int sample(int m,int x,int y) {
        int w=atlas.getWidth()/2,h=atlas.getHeight()/2;
        return atlas.getRGB(w*(m%2)+9+mirror(x,w-18),h*(m/2)+9+mirror(y,h-18));
    }
    static void render(int id,BufferedImage source,File file)throws Exception {
        int w=source.getWidth()*6,h=source.getHeight()*6;
        var out=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        var g=out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(source,0,0,w,h,null); g.dispose();
        int[] base=out.getRGB(0,0,w,h,null,0,w);
        boolean island=id==37||id==38||id==40;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int i=y*w+x,c=base[i], r=c>>16&255,green=c>>8&255,b=c&255;
            if(luma(c)<9)continue;
            if(island && b>green && b>r+8) {
                double wave=3*Math.sin(y*.8+Math.sin(x*.06+y*.1))+2*Math.cos(x*.14+y*.31);
                out.setRGB(x,y,rgb(r,green+wave,b+wave*1.7));continue;
            }
            int m=green>r*1.03&&green>b*1.3?0:r>b*1.24&&green>r*.78?1:r>green*1.25?3:2;
            int u=x+id*73+(int)(11*Math.sin(y*.013)),v=y+id*41+(int)(9*Math.sin(x*.011));
            int tex=sample(m,u,v);
            double t=luma(tex);
            double grain=t-luma(sample(m,u+2,v+2));
            double relief=grain*.37+(t-luma(sample(m,u/3,v/3)))*.31;
            double edge=luma(base[Math.max(0,y-5)*w+Math.max(0,x-4)])-
                        luma(base[Math.min(h-1,y+5)*w+Math.min(w-1,x+4)]);
            double light=relief-edge*.16;
            double mix=m==0?.44:m==2?.14:.27;
            out.setRGB(x,y,rgb(r*(1-mix)+(tex>>16&255)*mix+light,
                green*(1-mix)+(tex>>8&255)*mix+light,b*(1-mix)+(tex&255)*mix+light));
        }
        var writer=ImageIO.getImageWritersByFormatName("jpeg").next();
        try(var stream=ImageIO.createImageOutputStream(file)){
            writer.setOutput(stream);
            var param=writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(.94f);
            writer.write(null,new IIOImage(out,null,null),param);
        } finally {writer.dispose();}
    }
    public static void main(String[] args)throws Exception {
        atlas=ImageIO.read(new File("tools/art/surfaces.png"));
        for(int id=18;id<=40;id++)
            render(id,ImageIO.read(new File(args[0]+"/"+id+"/static-source.png")),
                new File(args[1]+"/lvl0"+id+".jpg"));
    }
}
