import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Height-field reliefs authored in original 16-unit cells. */
public class BattleProps {
    static final String[] names={"pewter","brass","cedar","split","garnet","ochre"};
    static final int[] colors={0xa6a399,0xd09a44,0x9d5353,0x8b4140,0x984447,0xa57731};
    static double clamp(double a){return Math.min(1,Math.max(0,a));}
    static double ridge(double d,double w){return clamp(1-Math.abs(d)/w);}
    static double radius(int k,double x,double y){
        return switch(k){
            case 0,3,4 -> Math.abs(x)+Math.abs(y);
            default -> Math.max(Math.abs(x),Math.abs(y))+.028*Math.min(Math.abs(x),Math.abs(y));
        };
    }
    static double height(int k,double x,double y){
        double d=radius(k,x,y);
        double fold=Math.abs(Math.abs(x)-Math.abs(y));
        double z=switch(k){
            case 0 -> 1.3*(1-d)+.23*ridge(d-.83,.16);
            case 1 -> .88*(1-d)+.09*ridge(d-.9,.095);
            case 2,5 -> .34*ridge(d-.82,.2)+.17*ridge(fold,.18)+.075*ridge(d-.47,.09);
            default -> .69*(1-d)+.19*ridge(d-.84,.14)+.105*ridge(x,.09);
        };
        return z+Math.min(.24,(1-d)*3);
    }
    static int color(double x){return (int)(255*clamp(x/255));}
    static int pixel(int k,double x,double y){
        double scale=switch(k){case 0->5.7;case 1->6.46;case 2->4.45;case 5->4.1;default->7.26;};
        x=(x-(k==2?7.45:8))/scale;y=(y-(k==2?7.45:8))/scale;
        double d=radius(k,x,y),drop=radius(k,x-.23,y-.28);
        if(d>1) return ((int)(132*clamp((1.18-drop)/.32)))<<24|0x140c09;
        double eps=.012;
        double dx=(height(k,x+eps,y)-height(k,x-eps,y))/(2*eps);
        double dy=(height(k,x,y+eps)-height(k,x,y-eps))/(2*eps);
        double norm=Math.sqrt(1+dx*dx+dy*dy);
        double diffuse=(.53*dx+.64*dy+.55)/norm;
        double gloss=Math.pow(clamp((.31*dx+.38*dy+.87)/norm),13);
        double fine=Math.sin(x*177+y*139)*Math.sin(y*204-x*102);
        int tex=BattleTerrain.sample(k==2||k==5?3:2, (int)(155*x)+k*68,(int)(155*y)+k*94);
        double grain=(BattleTerrain.luma(tex)-(k==2||k==5?59:112))*.46+fine*5;
        double exposure=.63+.5*diffuse;
        double glint=(k<2?110:55)*gloss+grain+19*ridge(d-.94,.025);
        int c=k==3&&x<0?0xb17c43:colors[k];
        return 0xff000000|color((c>>16)*exposure+glint)<<16|
            color((c>>8&255)*exposure+glint)<<8|color((c&255)*exposure+glint);
    }
    public static void main(String[] args)throws Exception{
        BattleTerrain.atlas=ImageIO.read(new File("tools/art/surfaces.png"));
        for(int k=0;k<names.length;k++){
            var image=new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);
            for(int y=0;y<128;y++)for(int x=0;x<128;x++){
                int a=0,r=0,g=0,b=0;
                for(int s=0;s<4;s++){
                    int c=pixel(k,(x+.25+.5*(s&1))/8,(y+.25+.5*(s>>1))/8);
                    int alpha=c>>>24;a+=alpha;
                    r+=(c>>16&255)*alpha;g+=(c>>8&255)*alpha;b+=(c&255)*alpha;
                }
                if(a>0) image.setRGB(x,y,(a/4)<<24|r/a<<16|g/a<<8|b/a);
            }
            ImageIO.write(image,"png",new File(args[0],names[k]+".png"));
        }
    }
}
