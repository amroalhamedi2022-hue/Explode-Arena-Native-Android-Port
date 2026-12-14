import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Row zero follows the sixteen reward records. Row one contains two
 * eight-frame animation strips sharing an identical orb and ground pivot. */
public final class ArenaSymbols {
    static Graphics2D g;
    static Color c(int n){return new Color(n);}
    static void fill(Shape p,int color){g.setColor(c(color));g.fill(p);}
    static void stroke(Shape p,int color,float w){
        g.setStroke(new BasicStroke(w,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.setColor(c(color));g.draw(p);
    }
    static Shape dot(int x,int y,int r){return new Ellipse2D.Float(x-r,y-r,r*2,r*2);}
    static Path2D line(int... xy){
        var p=new Path2D.Float();p.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2)p.lineTo(xy[i],xy[i+1]);
        return p;
    }
    static void orb(int frame,boolean remote){
        int accent=remote?0x4ce4ff:0xff9623;
        double phase=frame*Math.PI/4;
        var core=dot(64,72,49);
        var tail=new CubicCurve2D.Float(77,28,78,5,92,24,98,12);
        stroke(tail,0x141625,10);stroke(tail,0xd6ad66,5);
        fill(new RoundRectangle2D.Float(60,16,27,21,7,7),0x191e25);
        stroke(line(64,21,83,21),0xe1bc73,5);
        g.setPaint(new RadialGradientPaint(46,48,78,new float[]{0,.23f,.55f,.84f,1},
            new Color[]{c(0x899cad),c(0x384457),c(0x141927),c(0x080d15),c(0x48435a)}));
        g.fill(core);stroke(core,0x040913,4);
        stroke(new Arc2D.Float(19,27,90,90,57,101,Arc2D.OPEN),0x97bad6,2);
        stroke(new Arc2D.Float(20,28,88,88,235,84,Arc2D.OPEN),0x83613f,2);
        stroke(new Arc2D.Float(30,37,55,49,103,48,Arc2D.OPEN),0xf2f8ff,6);
        int hot=(int)(7+2*Math.cos(phase));
        g.setPaint(new RadialGradientPaint(99,13,24,new float[]{0,.3f,1},
            new Color[]{Color.WHITE,c(accent),new Color(accent&0xffffff,true)}));
        g.fill(dot(99,13,24));
        fill(dot(99,13,hot),accent);fill(dot(99,13,4),0xffffe9);
        if(remote){
            stroke(new Arc2D.Float(52,73,24,21,40,100,Arc2D.OPEN),accent,4);
            fill(dot(64,85,4),accent);
        }
    }
    static void badge(BufferedImage source,int i){
        // The medallions share one pivot and leave a four-pixel gutter for filtering.
        double w=source.getWidth()/4.,h=source.getHeight()/4.;
        var tile=new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<128;y++)for(int x=0;x<128;x++){
            double alpha=Math.min(1,60-Math.hypot(x-63.5,y-63.5));
            if(alpha<=0)continue;
            int r=0,b=0,g=0;
            for(int j=0;j<3;j++)for(int k=0;k<3;k++){
                int u=(int)((i%4+.5+(x-64+(k+.5)/3)*.00828)*w);
                int v=(int)((i/4+.5+(y-64+(j+.5)/3)*.00828)*h);
                int color=source.getRGB(u,v);
                r+=color>>16&255;g+=color>>8&255;b+=color&255;
            }
            tile.setRGB(x,y,(int)(alpha*255)<<24|r/9<<16|g/9<<8|b/9);
        }
        g.drawImage(tile,0,0,null);
    }
    static int channel(double c){return (int)Math.max(0,Math.min(255,c));}
    static void temper(BufferedImage image){
        // Texture stays fixed across the pulse and remote variants.
        var random=new java.util.Random(314159);
        for(int y=28;y<121;y++)for(int x=16;x<113;x++){
            double dx=(x-64.)/48,dy=(y-72.)/48;
            double z=1-dx*dx-dy*dy;
            if(z<.04)continue;
            double bevel=Math.sqrt(z);
            double mottling=6*Math.sin(19*dx+7*bevel)*Math.cos(12*dy-9*bevel);
            double grain=6*random.nextGaussian()+mottling;
            double reflection=Math.exp(-Math.pow((dy+.23*dx+.38*bevel)*8,2))*21;
            double patina=Math.max(0,grain-5)*Math.max(0,dy+.4);
            for(int i=0;i<16;i++){
                int u=x+128*i,v=128+y,c=image.getRGB(u,v);
                if((c&255)>165)continue;
                double light=grain+reflection;
                image.setRGB(u,v,(c&0xff000000)|channel((c>>16&255)+light+patina*2)<<16|
                    channel((c>>8&255)+light+patina*.62)<<8|channel((c&255)+light));
            }
        }
    }
    public static void main(String[] args)throws Exception{
        var source=ImageIO.read(new File("tools/art/rewards.png"));
        var sheet=new BufferedImage(2048,256,BufferedImage.TYPE_INT_ARGB);
        for(int i=0;i<32;i++){
            g=sheet.createGraphics();g.translate(i%16*128,i/16*128);g.clipRect(0,0,128,128);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            if(i<16)badge(source,i);else orb(i%8,i>=24);
            g.dispose();
        }
        temper(sheet);
        ImageIO.write(sheet,"png",new File(args[0]));
    }
}
