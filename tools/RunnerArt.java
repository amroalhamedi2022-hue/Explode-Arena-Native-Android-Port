import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Native pose authoring for the large green runner. Frames are generated independently
 * from joint positions in a 32 by 36 canvas. No source bitmap is sampled. */
public final class RunnerArt {
    static Graphics2D g;
    static final int D=4;
    static final int[] skin={0xcaff86,0x68ec39,0x20ac27,0x086823,0x033918};
    static final int[] shade={0x72c549,0x47ae28,0x198321,0x055421,0x032715};
    static final int[] glass={0xffffff,0xf9ffe1,0xc4deb0,0x729477,0x304839};
    static void oval(double x,double y,double w,double h,int[] palette) {
        var ellipse=new Ellipse2D.Double(x-w,y-h,w*2,h*2);
        var colors=new Color[5];
        for(int i=0;i<5;i++) colors[i]=new Color(palette[i]);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(x-w*.35,y-h*.52),1.55f,
            new Point2D.Double(x-w*.35,y-h*.52),new float[]{0,.19f,.44f,.74f,1},colors,
            MultipleGradientPaint.CycleMethod.NO_CYCLE,MultipleGradientPaint.ColorSpaceType.SRGB,
            new AffineTransform(w,0,0,h,x*(1-w)+w*.35*(w-1),y*(1-h)+h*.52*(h-1))));
        g.fill(ellipse);
    }
    static void stroke(Shape path,double size,int color) {
        g.setStroke(new BasicStroke((float)size,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.setColor(new Color(color));
        g.draw(path);
    }
    static void limb(double x,double y,double a,double b,double u,double v,boolean lit) {
        Shape joint=new QuadCurve2D.Double(x,y,a,b,u,v);
        stroke(joint,3.1,0x052f14);
        stroke(joint,2.65,lit?0x118327:0x075519);
        stroke(new QuadCurve2D.Double(x-.4,y-.46,a-.4,b-.46,u-.4,v-.46),1.07,lit?0x56ca33:0x229a26);
    }
    static void antenna(double x,double y,double dx,double top) {
        var stalk=new QuadCurve2D.Double(x,y,x+dx*.27,top+2.6,x+dx,top);
        stroke(stalk,1.05,0x064221);
        stroke(stalk,.52,0x62cc34);
        oval(x+dx,top,1.34,1.27,skin);
    }
    static void eye(double x,double y,double look) {
        oval(x,y,1.72,1.98,shade);
        oval(x,y-.18,1.4,1.52,glass);
        oval(x+look*.58,y, .78,1.01,new int[]{0x6ea38c,0x254f3b,0x162c24,0x040e0d,0x000700});
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(x+look*.58-.43,y-.69,.53,.57));
    }
    static void pose(int frame) {
        int facing=frame/8;
        double a=(frame%8)*Math.PI/4;
        double step=Math.sin(a-Math.PI*.25),lift=Math.cos(a-Math.PI*.25);
        boolean side=facing==0 || facing==2, back=facing==3;
        double bob=-.9*Math.cos(a*2-.65);
        double x=side ? 17 : back ? 15+.24*step : 16.7-1.04*step;
        double y=(facing==1?19.8:back?16.95:17.85)+bob;
        if(facing==2){g.translate(32,0);g.scale(-1,1);}
        for(int s:new int[]{-1,1}) {
            double stride=step*s;
            double foot=x+(side?stride*8.4-1:s*3.4);
            double sole=29.3-3.55*Math.max(0,lift*s)+(side?0:(back?-1:1)*stride);
            limb(x+s*1.7,y+3,x+(side?4.6:s*4),y+6.7,foot,sole-1,s==1);
            oval(foot+(side?.85:0),sole,side?2.54:1.94,1.37,s==1?skin:shade);
        }
        if(side) {
            limb(x+2,y,x+3,y+6,x+5+step*3,y+3,false);
            oval(x+5+step*3,y+3,1.85,2,shade);
        }
        oval(x,y+1,side?5.6:6.1,7.55,skin);
        oval(x+(side?1.3:0),y+2.6,side?4.6:5.6,5.65,skin);
        if(!back) {
            // Broad smiling jaw and folded lower lip.
            double mid=x+(side?2.75:0);
            oval(mid,y+.85,side?4.18:5.35,4.32,new int[]{0x27370f,0x183210,0x0c2514,0x071a0e,0x061107});
            oval(mid+.35,y+3.05,2.68,1.05,shade);
            stroke(new QuadCurve2D.Double(mid-3.8,y+3,mid,y+8.1,mid+4.2,y+2.8),.93,0x42b82c);
        }
        if(side) antenna(x,y-6,2.8+lift*2,1.65+Math.max(0,bob));
        else for(int s:new int[]{-1,1}) antenna(x+s*3,y-5,s*4.3+step*1.3,back?2+lift*s*.6:9.55+bob*.5);
        oval(x+(side?1.5:0),y-4.27,side?5.98:6.22,4.45,skin);
        if(side) eye(x+3.85,y-4.7,1);
        else if(!back) for(int s:new int[]{-1,1}) eye(x+s*2.56,y-4.2,0);
        else for(int i=0;i<4;i++) oval(x,y-5+i*2.6,.92,.7,shade);
        for(int s:new int[]{-1,1}) {
            if(side && s==1) continue;
            double hand=x+(side?-2-step*4.85:s*6.5);
            double hy=y+4.7-(side?2.2*step:s*lift*2.4);
            limb(x+(side?-3:s*4.3),y-.12,x+(side?-7.7:s*8.9),y+3.3,hand,hy,true);
            oval(hand,hy,1.94,2.19,skin);
            for(int j=-1;j<=1;j++) oval(hand+j*.9,hy+.9-j*.22,.64,1,skin);
        }
    }
    public static void main(String[] args) throws Exception {
        var sheet=new BufferedImage(32*D*32,36*D,BufferedImage.TYPE_INT_ARGB);
        for(int f=0;f<32;f++) {
            g=sheet.createGraphics();
            g.scale(D,D); g.translate(f*32,0); g.clipRect(0,0,32,36);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            pose(f); g.dispose();
        }
        ImageIO.write(sheet,"png",new File(args[0]));
    }
}
