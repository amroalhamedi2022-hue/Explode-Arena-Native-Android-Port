import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Random;
import javax.imageio.ImageIO;

/** Offline material pass for the campaign's pressure bulkheads. World units are
 * logical pixels. The input contains fixed wall identities only, never loot or gates. */
public final class Foundry {
    static final int D = 6;
    static Graphics2D g;
    static Random random;
    static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
    static int rgb(int r, int a, int b) { return clamp(r)<<16 | clamp(a)<<8 | clamp(b); }
    static void fill(Shape s, Paint paint) { g.setPaint(paint); g.fill(s); }
    static void rect(double x,double y,double w,double h,int color) {
        fill(new Rectangle2D.Double(x,y,w,h), new Color(color));
    }
    static void line(double x,double y,double u,double v,double w,int color) {
        g.setStroke(new BasicStroke((float)w));
        g.setColor(new Color(color));
        g.draw(new Line2D.Double(x,y,u,v));
    }
    static void plate(double x,double y,double w,double h,double r,int... stops) {
        float[] p = new float[stops.length];
        Color[] c = new Color[p.length];
        for(int i=0;i<p.length;i++){ p[i]=i/(p.length-1f); c[i]=new Color(stops[i]); }
        fill(new RoundRectangle2D.Double(x,y,w,h,r,r),
            new LinearGradientPaint(0,(float)y,0,(float)(y+h),p,c));
    }
    static void bolt(double x, double y, double r) {
        for(int i=0;i<3;i++) {
            double q=r*(1-i*.22);
            fill(new Ellipse2D.Double(x-q,y-q+(i==0?.18:0),2*q,2*q),
                new Color(i==0 ? 0xe1e4dd : i==1 ? 0x19212a : 0x7d8588));
        }
        line(x-r*.38,y+r*.23,x+r*.38,y-r*.23,r*.25,0x151e23);
    }
    static void steel(int tile) {
        // Two bevels, a recessed side and a milled edge beneath the upper shell.
        plate(.1,.15,15.8,15.8,1,0x60696e,0x303741,0x101720);
        plate(.25,.4,15.5,14.4,1,0x9ba7ac,0x505860,0x2c343e);
        if(tile==709) {
            for(int j=0;j<2;j++) {
                int y=8*j;
                plate(.25,y,9.9,7.9,.6,0xe9edec,0xa0aab0,0x71787c,0x454e55);
                for(int k=0;k<3;k++) {
                    line(10,y+1+k*2,15,y+3+k*2,1,0x141c22);
                    line(10,y+.5+k*2,15,y+2.5+k*2,.25,0xb1b6ad);
                }
                line(.7,y+.4,.7,y+7,.5,0xe2e5dd);
                line(8.7,y+.6,8.7,y+6,.42,0x454d53);
                bolt(2.1,y+2,.65);
            }
            return;
        }
        plate(.2,.15,15.6,11.8,.8,0xf4f4ec,0xc3c7c5,0x82888a,0x626d71,0xa4aaa5);
        for(int i=1;i<14;i+=4) line(i,12,i+2.3,14.5,1.3,0x171c20);
        if(tile==681 || tile==682) {
            for(int i=0;i<2;i++) {
                int x=8*i;
                plate(x+.3,.35,7.4,9.85,.72,0xf3f2e9,0xb3bab9,0x8d9599,0x6e777a,0xb1b5af);
                line(x+.68,.6,x+.68,9.5,.44,0xe8e8df);
                line(x+7.6,.65,x+7.6,10,.4,0x485055);
                bolt(x+5.9,2,.66); bolt(x+2,8.2,.62);
            }
        } else if(tile==679 || tile==9) {
            plate(4,0,8,11,.7,0x697579,0xb1bab9,0x758185);
            bolt(8,5.4,3.65);
            for(int x:new int[]{1,15}) for(int y:new int[]{2,9}) bolt(x,y,.6);
        } else {
            // The bright inset is present only on the free-standing relay and its end cap.
            plate(2,2,12,11,1.5,0x373f42,0x161c1f,0x71787b);
            plate(2.6,2.6,10.8,8.8,1,0xc2cac8,0x656e76,0x333e47);
            plate(3.35,3.5,9.3,5,.5,0x141f27,0x51616f);
            for(int x=4;x<=11;x+=2) rect(x,4.2,.72,3.5,0x141c24);
            if(tile==731 || tile==729) {
                plate(5.15,3.6,5.7,3.9,.6,0x654319,0xe7b14c,0xffdb87);
                plate(10.7,3.6,1.35,3.9,.2,0x71d1e9,0xe8ffff,0x779ac4);
            }
            for(int x:new int[]{1,15}) bolt(x,1.65,.7);
        }
    }
    static double grain(int x,int y) {
        int h=x*374761393+y*668265263;
        h=(h^(h>>>13))*1274126177;
        return (h^(h>>>16))/2147483648.0;
    }
    static double noise(double x,double y) {
        int u=(int)x,v=(int)y;
        double a=x-u,b=y-v;
        return (grain(u,v)*(1-a)+grain(u+1,v)*a)*(1-b)
            +(grain(u,v+1)*(1-a)+grain(u+1,v+1)*a)*b;
    }
    static void floor(int w,int h) {
        // Stamped diamond tread, expansion joints and uneven oxidised steel.
        for(int y=0;y<h;y+=32) for(int x=0;x<w;x+=32) {
            int t=random.nextInt(12);
            plate(x,y,32,32,.6,0x626971+t*0x10101,0x444952+t*0x10101,0x515961+t*0x10101);
            for(int v=2;v<32;v+=4) for(int u=2;u<32;u+=4) {
                double s=((u+v)%8==0?1:-1)*1.2;
                double a=x+u,b=y+v;
                line(a-s,b-.85,a+s,b+1.55,1.08,0x343b45);
                line(a-s,b-1.25,a+s,b+1.15,.9,0x686f76);
                line(a-s,b-1.55,a+s,b+.85,.32,0x82888b);
            }
            line(x,y,x+32,y,.55,0x1b222b); line(x,y,x,y+32,.55,0x1b222b);
            line(x+.55,y+.5,x+31.55,y+.5,.22,0xa3a7a8);
            for(int j:new int[]{2,30}) for(int k:new int[]{2,30}) bolt(x+j,y+k,.69);
        }
    }
    public static void main(String[] args) throws Exception {
        var in=new java.util.Scanner(System.in);
        int cols=in.nextInt(),rows=in.nextInt();
        int[] tiles=new int[cols*rows];
        for(int i=0;i<tiles.length;i++) tiles[i]=in.nextInt();
        random=new Random(8129+Integer.parseInt(args[0]));
        int w=cols*16,h=rows*16;
        var out=new BufferedImage(w*D,h*D,BufferedImage.TYPE_INT_RGB);
        g=out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(D,D);
        floor(w,h);
        // Soft penumbra and short contact, entirely underneath the geometry.
        for(int i=0;i<tiles.length;i++) if(tiles[i]>0) {
            int x=i%cols*16,y=i/cols*16;
            for(int k=12;k>=0;k--) {
                double r=k*.25;
                fill(new RoundRectangle2D.Double(x+2-r,y+3-r,16+2*r,16+2*r,2+r,2+r),
                    new Color(3,8,15,19));
            }
            fill(new RoundRectangle2D.Double(x-.65,y-.5,17.8,18,2,2),new Color(1,6,11,105));
        }
        for(int i=0;i<tiles.length;i++) if(tiles[i]>0) {
            int x=i%cols*16,y=i/cols*16;
            g.translate(x,y); steel(tiles[i]); g.translate(-x,-y);
        }
        // Fine edge wear and anisotropic brushing at final pixel density.
        for(int i=0;i<w*h/7;i++) {
            double x=random.nextDouble()*w,y=random.nextDouble()*h;
            g.setColor(new Color(235,228,203,random.nextInt(46)));
            g.setStroke(new BasicStroke(.13f));
            g.draw(new Line2D.Double(x,y,x+random.nextDouble()*3,y+random.nextGaussian()*.65));
        }
        g.dispose();
        for(int y=0;y<h*D;y++) for(int x=0;x<w*D;x++) {
            int c=out.getRGB(x,y);
            double u=x/(double)D,v=y/(double)D;
            double patina=noise(u/6,v/6)*8+noise(u/1.9,v/1.9)*6+noise(u/28,v/28)*11;
            double rough=grain(x,y)*9+grain(x/12,y)*5+patina;
            int tint=(int)(Math.max(0,patina-6)*.75);
            int l=(int)rough;
            out.setRGB(x,y,rgb((c>>16&255)+l+tint,(c>>8&255)+l,(c&255)+l-tint));
        }
        ImageIO.write(out,"png",new File(args[1]));
    }
}
