import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import jdk.jfr.consumer.*;

/** Compare top Java frames in two Java Flight Recorder execution samples. */
public class TraceFold {
    record Profile(Map<String,Long> counts, long total) {
        Profile {
            counts = Map.copyOf(counts);
            if (total <= 0) throw new IllegalArgumentException("No usable jdk.ExecutionSample frames");
        }
        double share(String method) { return 100.0 * counts.getOrDefault(method,0L) / total; }
    }
    record Change(String method, double before, double after) {
        double delta() { return after - before; }
    }

    static Profile read(Path file) throws IOException {
        Map<String, Long> counts = new HashMap<>();
        long total = 0;
        try (RecordingFile input = new RecordingFile(file)) {
            while (input.hasMoreEvents()) {
                RecordedEvent event = input.readEvent();
                if (!event.getEventType().getName().equals("jdk.ExecutionSample")) continue;
                RecordedStackTrace stack = event.getStackTrace();
                if (stack == null) continue;
                for (RecordedFrame frame : stack.getFrames()) {
                    if (!frame.isJavaFrame() || frame.getMethod() == null) continue;
                    RecordedMethod m = frame.getMethod();
                    String key = m.getType().getName()+"#"+m.getName()+m.getDescriptor();
                    counts.merge(key,1L,Long::sum);
                    total++;
                    break;
                }
            }
        }
        if (total == 0) throw new IllegalArgumentException(file+": no usable execution samples. Enable jdk.ExecutionSample and record a longer workload.");
        return new Profile(counts,total);
    }

    static List<Change> diff(Profile a, Profile b) {
        Set<String> keys = new HashSet<>(a.counts.keySet());
        keys.addAll(b.counts.keySet());
        return keys.stream().map(k -> new Change(k,a.share(k),b.share(k)))
            .sorted(Comparator.comparingDouble((Change c)->Math.abs(c.delta())).reversed()
                .thenComparing(Change::method)).toList();
    }

    static void tests() {
        Profile a = new Profile(Map.of("A",3L,"B",1L),4);
        Profile b = new Profile(Map.of("A",2L,"C",6L),8);
        var changes = diff(a,b);
        if (changes.size()!=3 || !changes.get(0).method.equals("C") ||
            changes.get(0).delta()!=75 || changes.get(1).delta()!=-50 ||
            changes.get(2).delta()!=-25) throw new AssertionError("normalization or union");
        if (diff(a,a).stream().anyMatch(c->c.delta()!=0)) throw new AssertionError("identity");
        if (!diff(a,a).get(0).method.equals("A")) throw new AssertionError("tie order");
        try { new Profile(Map.of(),0); throw new AssertionError("empty profile"); }
        catch (IllegalArgumentException expected) { /* expected */ }
        System.out.println("PASS: union, normalization, identity, tie order, empty profile");
    }

    public static void main(String[] args) {
        if (args.length==1 && args[0].equals("--test")) { tests(); return; }
        try {
            if (args.length<2 || args.length>4)
                throw new IllegalArgumentException("Usage: java TraceFold.java before.jfr after.jfr [limit] [--csv]");
            boolean csv = args.length>=3 && args[args.length-1].equals("--csv");
            int n = args.length-(csv?1:0);
            if (n>3) throw new IllegalArgumentException("Expected --csv as last argument");
            int limit = n==3 ? Integer.parseInt(args[2]) : 15;
            if (limit<1) throw new IllegalArgumentException("Limit must be positive");
            Profile a=read(Path.of(args[0])), b=read(Path.of(args[1]));
            System.err.printf("Usable samples: %,d before / %,d after%n",a.total,b.total);
            if (Math.min(a.total,b.total)<100) System.err.println("Small sample. Repeat with a longer recording.");
            System.out.println(csv?"before_pct,after_pct,delta_pp,method":"  BEFORE    AFTER   DELTA pp  METHOD");
            for (Change c : diff(a,b).stream().limit(limit).toList()) {
                if(csv) System.out.printf(Locale.ROOT,"%.5f,%.5f,%.5f,\"%s\"%n",c.before,c.after,c.delta(),c.method.replace("\"","\"\""));
                else System.out.printf(Locale.ROOT,"%7.2f%% %7.2f%% %+9.2f  %s%n",c.before,c.after,c.delta(),c.method);
            }
        } catch (IOException | IllegalArgumentException ex) {
            System.err.println("TraceFold: "+ex.getMessage());
            System.exit(2);
        }
    }
}
