import jdk.jfr.Recording;
import java.nio.file.Path;
import java.time.Duration;

/** Generates two local recordings with deliberately different hot loops. */
public class Workload {
    static volatile long sink;
    static long rotate(long x) {
        for(int i=0;i<100000;i++) x=Long.rotateLeft(x+i,13)^x;
        return x;
    }
    static long multiply(long x) {
        for(int i=0;i<100000;i++) x=x*1664525L+1013904223L;
        return x;
    }
    static void capture(String file, boolean first) throws Exception {
        try (Recording r=new Recording()) {
            r.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5)).withStackTrace();
            r.start();
            long until=System.nanoTime()+3_000_000_000L;
            while(System.nanoTime()<until) sink=first?rotate(sink):multiply(sink);
            r.stop();
            r.dump(Path.of(file));
        }
    }
    public static void main(String[] args) throws Exception {
        capture("rotate.jfr",true);
        capture("multiply.jfr",false);
    }
}
