package us.colterw.kiosk.companion;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;
final class ArtworkWorkerTest {
    static void until(BooleanSupplier condition)throws Exception {
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
        while(!condition.getAsBoolean()){
            if(System.nanoTime()>end)throw new AssertionError("Artwork worker timed out");
            Thread.sleep(5);
        }
    }
    static void check(boolean value){if(!value)throw new AssertionError("Artwork worker invariant");}
    static void run()throws Exception {
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        List<String> calls=Collections.synchronizedList(new ArrayList<>());
        ArtworkWorker worker=new ArtworkWorker((base,picture,player)->{
            calls.add(picture);
            if(picture.equals("first")){entered.countDown();check(release.await(2,TimeUnit.SECONDS));}
            byte[] pixels=new byte[ArtworkRaster.BYTES];pixels[0]=(byte)(picture.equals("latest")?9:1);return pixels;
        });
        try{
            check(worker.update("base","first","player","one")==null);
            check(entered.await(2,TimeUnit.SECONDS));
            for(int i=0;i<100;i++)worker.update("base","first","player","one");
            check(worker.update("base","skipped","player","two")==null);
            check(worker.update("base","latest","player","three")==null);
            release.countDown();
            until(()->worker.update("base","latest","player","three")!=null);
            check(calls.equals(Arrays.asList("first","latest")));
            byte[] expected=new byte[ArtworkRaster.BYTES];expected[0]=9;
            check(worker.update("base","latest","player","three").frames().id().equals(new ArtworkFrames(expected).id()));
            check(worker.update("","","","")==null); // stop immediately clears last cover
        }finally{release.countDown();worker.close();}
        check(worker.update("base","latest","player","three")==null);
        AtomicInteger attempts=new AtomicInteger();AtomicLong clock=new AtomicLong();
        ArtworkWorker failure=new ArtworkWorker((a,b,c)->{attempts.incrementAndGet();throw new java.io.IOException("private URL");},clock::get);
        try{
            failure.update("base","picture","player","track");until(()->attempts.get()==1);
            for(int i=0;i<100;i++)failure.update("base","picture","player","track");
            check(attempts.get()==1);
            until(()->{clock.addAndGet(30001);failure.update("base","picture","player","track");return attempts.get()==3;});
            for(int i=0;i<100;i++){clock.addAndGet(30001);failure.update("base","picture","player","track");}
            check(attempts.get()==3);
        }finally{failure.close();}
    }
}
