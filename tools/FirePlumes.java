import java.io.File;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

/** Seven continuous pieces of a cross. Evaluate noise in periodic cell coordinates
 * so there is no hard cut where a flame continues into the next cell. */
public final class FirePlumes {
    static double sat(double v){return Math.min(1,Math.max(0,v));}
    static int channel(double v){return (int)Math.round(255*sat(v));}
    // Smooth periodic turbulence, advected upwards between samples. Each octave
    // wraps across the exact two-unit cell so connector pixels are shared.
    static double hash(int x,int y,int n){
        int h=Math.floorMod(x,n)*73856093 ^ Math.floorMod(y,n)*19349663 ^ n*83492791;
        h=(h^(h>>>16))*0x7feb352d;
        h=(h^(h>>>15))*0x846ca68b;
        return (h^(h>>>16))/2147483648.;
    }
    static double mix(double a,double b,double t){return a+(b-a)*t;}
    static double noise(double x,double y,int n){
        x=x*n*.5+19.21;y=y*n*.5+9.73;
        int i=(int)Math.floor(x),j=(int)Math.floor(y);
        x-=i;y-=j;x*=x*(3-2*x);y*=y*(3-2*y);
        return mix(mix(hash(i,j,n),hash(i+1,j,n),x),
            mix(hash(i,j+1,n),hash(i+1,j+1,n),x),y);
    }
    static double cloud(double x,double y){
        return .56*noise(x,y,4)+.29*noise(x,y,9)+.16*noise(x,y,18)
            +.09*noise(x,y,35)+.042*noise(x,y,69);
    }
    static int sample(String part,int f,double x,double y){
        double t=f/28.,edge=1-Math.max(Math.abs(x),Math.abs(y));
        // Vary the vortex inside each segment, fading to the common flow at joins.
        double interior=edge*edge*(3-2*edge);
        double phase=switch(part){
            case "up" -> 1.45;case "down" -> 3.1;case "left" -> 4.5;
            case "right" -> 5.6;case "v" -> 2.4;case "h" -> .7;default -> 0;
        };
        double offset=.49*interior*Math.sin(phase);
        double lift=.35*interior*(Math.cos(phase)-.5);
        double drift=y+1.65*t+lift,wind=x-.18*t+offset;
        double a=cloud(wind,drift),b=cloud(wind+1.1,y+lift+.86*t);
        double curl=cloud(x+offset+.51*b+.12*t,drift-.58*a);
        double folds=cloud(wind+.31*curl+.21*b,drift+.35*a-.18*curl);
        double density=.54*a+.38*curl+.44*folds;
        double u=x,v=y;
        switch(part){
            case "up":u=-y;v=x;break;
            case "down":case "v":u=y;v=x;break;
            case "left":u=-x;break;
        }
        double reach=.39+.25*Math.sin(Math.PI*Math.sqrt(t))-.22*t;
        double dist=Math.abs(v);
        if(part.equals("center")){
            dist=Math.min(Math.abs(x),Math.abs(y));
            reach+=edge*(.34+.12*Math.sin(t*5));
        }else if(!part.equals("h")&&!part.equals("v")){
            dist=Math.hypot(v,Math.max(0,u+.79-1.09*sat(t*6)));
        }
        double boundary=reach-dist+.43*density+.12*b;
        double smoke=sat((t-.39)*2.15-.55*density+.15*b);
        double plasma=.39+boundary*.91+.43*folds+.27*curl-.63*t*t+.24*sat(1-t*6);
        double sheet=1-sat(Math.abs(folds+.23*curl-.08)*8);
        double heat=sat(plasma+sheet*.14);
        double opacity=sat(1+boundary*6)*sat((1-t)*4)*(1-.47*smoke);
        double halo=.38*sat(1+boundary*2.9)*(1-smoke)*(1-t);
        double r=.72+.95*heat,g=.046+.95*Math.pow(heat,1.36),blue=.014+.81*Math.pow(heat,4.85);
        double ash=.18+.23*a+.14*folds+.085*b;
        double cool=smoke*smoke*(3-2*smoke);
        return channel(Math.max(opacity,halo))<<24|channel(mix(r,ash,cool))<<16|
               channel(mix(g,ash*.89,cool))<<8|channel(mix(blue,ash*.82,cool));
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
