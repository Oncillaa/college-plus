package com.toha.college;

import java.io.InterruptedIOException;
import java.util.Arrays;

/** Bounded, single-channel page preparation. No Android or native dependency in the geometry. */
final class OcrPage {
    final int w,h; final byte[] a;
    OcrPage(int width,int height,byte[] pixels){
        if(width<1||height<1||(long)width*height!=pixels.length)throw new IllegalArgumentException("Invalid plane");
        w=width;h=height;a=pixels;
    }
    static void check()throws InterruptedIOException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Распознавание прервано.");
    }
    private static int clamp(int x,int lo,int hi){return x<lo?lo:Math.min(x,hi);}
    private static int pct(int[] hist,int n,int p){
        int target=Math.max(1,(n*p+99)/100),s=0;for(int i=0;i<256;i++){s+=hist[i];if(s>=target)return i;}return 255;
    }
    OcrPage uplift(int mode)throws InterruptedIOException{
        int edge=Math.max(w,h);
        double factor=mode==3&&h<95?Math.min(2.4,95.0/h):
            mode==2?Math.min(2.0,1650.0/edge):Math.min(1.7,1250.0/edge);
        factor=Math.min(factor,Math.sqrt(4_000_000.0/a.length));
        if(factor<1.17||w<4||h<4)return this;
        int nw=Math.max(1,(int)Math.round(w*factor)),nh=Math.max(1,(int)Math.round(h*factor));
        return sample(nw,nh,w/(double)nw,0,0,h/(double)nh,w/(2.0*nw)-.5,h/(2.0*nh)-.5,false);
    }
    /** Smooth local background follows a desk shadow while retaining antialiasing and faint glyphs. */
    OcrPage enhance()throws InterruptedIOException{
        int step=Math.max(1,(int)Math.sqrt(a.length/42000.0)),n=0;int[] hist=new int[256],edge=new int[256];int edges=0;
        for(int y=0;y<h;y+=step)for(int x=0;x<w;x+=step){int v=a[y*w+x]&255;hist[v]++;n++;
            if(y<h/12||y>=h-h/12||x<w/12||x>=w-w/12){edge[v]++;edges++;}}
        boolean invert=pct(hist,n,65)<100&&edges>0&&pct(edge,edges,65)<120;
        int lo=pct(hist,n,2),hi=pct(hist,n,97),spread=hi-lo;
        int gain=clamp((200*256)/Math.max(28,spread),256,920);
        int sz=clamp(Math.min(w,h)/10,32,104),nx=(w+sz-1)/sz,ny=(h+sz-1)/sz;
        int[] paper=new int[nx*ny],bin=new int[256];
        for(int j=0;j<ny;j++){
            check();
            for(int i=0;i<nx;i++){Arrays.fill(bin,0);int num=0;
                for(int y=j*sz;y<Math.min(h,(j+1)*sz);y+=2)for(int x=i*sz;x<Math.min(w,(i+1)*sz);x+=2){
                    int v=a[y*w+x]&255;bin[invert?255-v:v]++;num++;
                }
                paper[j*nx+i]=pct(bin,num,84);
            }
        }
        byte[] out=new byte[a.length];int[] left=new int[w],right=new int[w],blend=new int[w];
        for(int x=0;x<w;x++){
            int u=Math.max(0,((x<<8)+128)/sz-128);left[x]=Math.min(nx-1,u>>8);
            right[x]=Math.min(nx-1,left[x]+1);blend[x]=u&255;
        }
        for(int y=0;y<h;y++){
            if((y&63)==0)check();int v=Math.max(0,((y<<8)+128)/sz-128),j=Math.min(ny-1,v>>8),j2=Math.min(ny-1,j+1),t=v&255;
            for(int x=0,k=y*w;x<w;x++,k++){int x1=left[x],x2=right[x],r=blend[x];
                int top=paper[j*nx+x1]*(256-r)+paper[j*nx+x2]*r,bot=paper[j2*nx+x1]*(256-r)+paper[j2*nx+x2]*r;
                int bg=((256-t)*top+t*bot+32768)>>16,gray=a[k]&255;if(invert)gray=255-gray;
                int val=248-(((bg-gray)*gain)>>8);out[k]=(byte)clamp(val,0,255);
            }
        }
        return new OcrPage(w,h,out);
    }
    /** A few thousand dark samples vote on the direction of text baselines; no 90-degree guess. */
    double skew()throws InterruptedIOException{
        if(w<50||h<24)return 0;
        int stride=Math.max(1,(Math.max(w,h)+629)/630);
        int[] xs=new int[12000],ys=new int[12000];int n=0,all=0;
        int margin=Math.max(2,Math.min(w,h)/50),seed=134;
        // Reservoir avoids bias toward a corner when a photo contains a very dark margin.
        for(int y=margin;y<h-margin;y+=stride){
            if((y/stride&63)==0)check();
            for(int x=margin;x<w-margin;x+=stride){
                int v=a[y*w+x]&255;if(v>=188)continue;int i=all++;
                if(i>=xs.length){seed=seed*1664525+1013904223;int r=(seed>>>1)%(i+1);if(r>=xs.length)continue;i=r;}
                xs[i]=(x-w/2)/stride;ys[i]=y/stride;if(n<xs.length)n++;
            }
        }
        long possible=Math.max(1L,(long)(w/stride)*(h/stride));
        if(n<110||all>possible*.36)return 0;
        int guard=(int)Math.ceil(.16*w/stride)+4;
        double[] scores=new double[65];int[] bins=new int[h/stride+2*guard+8];double best=0;int at=32;
        for(int z=0;z<=64;z++){
            if((z&7)==0)check();double slope=Math.tan(Math.toRadians((z-32)*.25));Arrays.fill(bins,0);
            for(int i=0;i<n;i++){double pos=guard+ys[i]-slope*xs[i];int k=(int)pos,frac=(int)((pos-k)*8);
                bins[k]+=8-frac;bins[k+1]+=frac;}
            // Smoothed two-bin edge energy favours narrow aligned horizontal text strokes.
            double q=0;for(int i=2;i<bins.length;i++){int d=bins[i]-bins[i-2];q+=(double)d*d;}
            scores[z]=q;if(q>best){best=q;at=z;}
        }
        if(Math.abs(at-32)<2||at==0||at==64||best<1.16*scores[32])return 0;
        return (at-32)*.25;
    }
    OcrPage deskew(double degrees)throws InterruptedIOException{
        if(Math.abs(degrees)<.4||Math.abs(degrees)>8)return this;
        double angle=Math.toRadians(degrees),c=Math.cos(angle),s=Math.sin(angle);
        int nw=(int)Math.ceil(Math.abs(c)*w+Math.abs(s)*h),nh=(int)Math.ceil(Math.abs(s)*w+Math.abs(c)*h);
        if((long)nw*nh>6_500_000L||nw>6200||nh>6200)return this;
        double cx=(w-1)*.5,cy=(h-1)*.5,dx=(nw-1)*.5,dy=(nh-1)*.5;
        return sample(nw,nh,c,-s,s,c,cx-c*dx+s*dy,cy-s*dx-c*dy,true);
    }
    private OcrPage sample(int nw,int nh,double xx,double xy,double yx,double yy,double bx,double by,boolean white)throws InterruptedIOException{
        byte[] p=new byte[nw*nh];
        for(int y=0;y<nh;y++){
            if((y&31)==0)check();double sx=bx+xy*y,sy=by+yy*y;
            for(int x=0,k=y*nw;x<nw;x++,k++,sx+=xx,sy+=yx){
                if(white&&(sx<0||sy<0||sx>w-1||sy>h-1)){p[k]=(byte)255;continue;}
                int i=clamp((int)sx,0,w-1),j=clamp((int)sy,0,h-1),fx=clamp((int)((sx-i)*256),0,255),fy=clamp((int)((sy-j)*256),0,255);
                int ix=Math.min(i+1,w-1),jy=Math.min(j+1,h-1);
                int l=(a[j*w+i]&255)*(256-fx)+(a[j*w+ix]&255)*fx;
                int b=(a[jy*w+i]&255)*(256-fx)+(a[jy*w+ix]&255)*fx;
                p[k]=(byte)(((256-fy)*l+fy*b+32768)>>16);
            }
        }
        return new OcrPage(nw,nh,p);
    }
    /** Conservative lower bound, used only to decide whether to try another page segmentation. */
    int likelyLines()throws InterruptedIOException{
        int step=Math.max(1,(Math.max(w,h)+899)/900),minInk=Math.max(3,(w/step)/100);
        int start=-1,last=-1,rows=0,minGap=Math.max(2,h/(step*430));
        for(int y=0;y<h;y+=step){
            if((y/step&63)==0)check();int ink=0;
            for(int x=step;x<w-step;x+=step)if((a[y*w+x]&255)<175)ink++;
            boolean has=ink>=minInk&&ink<(w/(double)step)*.6;
            if(has){if(start<0)start=y;last=y;}
            else if(start>=0&&y-last>=minGap*step){
                if(last-start>=step&&last-start<h/3)rows++;start=-1;
            }
        }
        if(start>=0&&last-start>=step&&last-start<h/3)rows++;
        return rows;
    }
    OcrPage binary()throws InterruptedIOException{
        int radius=clamp(Math.min(w,h)/29,10,37),areaWidth;
        int[] column=new int[w];byte[] out=new byte[a.length];
        for(int j=0;j<=Math.min(h-1,radius);j++)for(int x=0;x<w;x++)column[x]+=a[j*w+x]&255;
        for(int y=0;y<h;y++){
            if((y&63)==0)check();
            int rows=Math.min(h-1,y+radius)-Math.max(0,y-radius)+1,sum=0;
            for(int x=0;x<=Math.min(w-1,radius);x++)sum+=column[x];
            for(int x=0;x<w;x++){
                areaWidth=Math.min(w-1,x+radius)-Math.max(0,x-radius)+1;
                int threshold=Math.min(228,sum/(rows*areaWidth)-9);
                out[y*w+x]=(a[y*w+x]&255)<threshold?0:(byte)255;
                if(x-radius>=0)sum-=column[x-radius];if(x+radius+1<w)sum+=column[x+radius+1];
            }
            int rem=y-radius,add=y+radius+1;
            for(int x=0;x<w;x++){if(rem>=0)column[x]-=a[rem*w+x]&255;if(add<h)column[x]+=a[add*w+x]&255;}
        }
        return new OcrPage(w,h,out);
    }
    OcrPage border(int n){
        if(n<=0)return this;int nw=w+2*n,nh=h+2*n;byte[] p=new byte[nw*nh];Arrays.fill(p,(byte)255);
        for(int y=0;y<h;y++)System.arraycopy(a,y*w,p,(y+n)*nw+n,w);return new OcrPage(nw,nh,p);
    }
}
