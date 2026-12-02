package cn.william.ridekit;
public class RideMathTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        RideMath m=new RideMath();
        check(m.accept(30,120,5,1000,1000,5),"first anchor");
        check(m.accept(30.00005,120,5,2000,2000,5),"valid move");
        check(m.distance>5 && m.distance<6 && m.speed==18,"metres and km/h");
        double before=m.distance;
        check(!m.accept(31,121,5,3000,3000,5),"teleport rejected");
        check(!m.accept(30,120,60,3000,3000,5),"poor accuracy rejected");
        check(!m.accept(30,120,5,3000,14000,5),"stale fix rejected");
        check(!m.accept(30,120,5,2000,3000,5),"duplicate rejected");
        check(m.distance==before,"invalid fixes cannot add distance");
        check(m.accept(30.00006,120,5,3000,3000,0),"stationary valid");
        check(m.speed==0 && m.distance==before,"stationary drift suppressed");
        check(m.accept(31,121,5,30000,30000,5),"long gap starts new segment");
        check(m.distance==before,"gap not joined");
        m.resetAnchor();
        check(m.accept(32,122,5,31000,31000,5) && m.distance==before,"pause reset preserves distance");
        check(!m.accept(Double.NaN,120,5,32000,32000,5),"NaN rejected");
        RideMath slow=new RideMath();
        slow.accept(30,120,5,1000,1000,1);
        for(int i=1;i<=5;i++)slow.accept(30+i*0.00001,120,5,1000+i*1000,1000+i*1000,1);
        check(slow.distance>3,"slow movement below 3m per fix must accumulate");
        System.out.println("RideMath: GPS filtering, slow movement, distance and pause checks passed");
    }
}
