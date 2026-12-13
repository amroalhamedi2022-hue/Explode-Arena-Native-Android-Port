import java.io.File;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/** Seven continuous pieces of a cross. Evaluate noise in periodic cell coordinates
 * so there is no hard cut where a flame continues into the next cell. */
public final class FirePlumes {
    static double sat(double v){return Math.min(1,Math.max(0,v));}
    static int channel(double v){return (int)Math.round(255*sat(v));}
    static double noise(double x,double y,double t){
        double a=Math.PI*x,b=Math.PI*y;
        return .46*Math.sin(4*a+2*b+t+Math.sin(5*b-t))
            +.31*Math.cos(7*b-3*a+1.7*t+Math.cos(4*a+t))
            +.16*Math.sin(13*a+8*b-t*3)+.07*Math.cos(27*b-19*a+t*2);
    }
    static int sample(String part,int f,double x,double y){
        double u=x,v=y;
        switch(part){
            case "up": u=-y;v=x;break;
            case "down": case "v":u=y;v=x;break;
            case "left":u=-x;break;
        }
        double t=f/27.,s=t*10.79;
        double n=noise(x,y,s),curl=noise(x+.18*n,y-.09*n,s+1);
        double edge=Math.min(1-Math.abs(x),1-Math.abs(y));
        double rough=.15*n+.09*curl;
        double radius=(.44+.24*Math.sin(Math.PI*t)-.21*t+rough)*(.76+.24*sat(t*12));
        double distance=Math.abs(v);
        if(part.equals("center")){
            distance=Math.min(Math.abs(x),Math.abs(y));
            distance-=Math.max(0,distance-Math.hypot(x,y)*.61)*sat(edge*4);
            radius+=.11*edge;
        }else if(!part.equals("v")&&!part.equals("h")){
            double cap=Math.max(0,u+.76-1.02*sat(t*5));
            distance=Math.hypot(v,cap);
        }
        double depth=(radius-distance)/.38;
        double smoke=sat((t-.43)*1.88+.24*curl);
        double heat=sat(depth*.56+.28+.21*curl+.13*n-.61*t*t+.19*sat(1-t*5));
        double opacity=sat(depth*1.6+.72)*sat(1.17-t*t)*(1-.61*smoke);
        double ember=sat((n+.23*curl-.73)*5)*sat((.96-distance)*5)*sat(1-t*t);
        opacity=Math.max(opacity,ember);
        double red=.78+.55*heat,green=.12+heat*.89,blue=.012+.79*Math.pow(heat,3.6);
        double ash=.23+.18*n+.09*curl;
        red+=(ash-red)*smoke;green+=(ash*.89-green)*smoke;blue+=(ash*.82-blue)*smoke;
        return channel(opacity)<<24|channel(red+ember)<<16|channel(green+.53*ember)<<8|channel(blue);
    }
    public static void main(String[] args)throws Exception{
        var dir=new File(args[0]);dir.mkdirs();
        for(String part:new String[]{"center","h","v","up","down","left","right"}){
            var sheet=new BufferedImage(3584,128,BufferedImage.TYPE_INT_ARGB);
            for(int f=0;f<28;f++)for(int y=0;y<128;y++)for(int x=0;x<128;x++)
                sheet.setRGB(128*f+x,y,sample(part,f,x/63.5-1,y/63.5-1));
            ImageIO.write(sheet,"png",new File(dir,"flame_"+part+".png"));
        }
    }
}
