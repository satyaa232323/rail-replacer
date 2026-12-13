import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;
import net.querz.nbt.io.*;
import net.querz.nbt.tag.*;

class NarrowScanner {
    static class Hit {
        String file, path, value;
        Hit(String f, String p, String v){ file=f; path=p; value=v; }
    }
    
    static void walk(Tag<?> t, String path, List<Hit> hits, String file, int chunk) {
        if (hits.size() >= 20) return;
        if (t instanceof StringTag) {
            String v = ((StringTag)t).getValue();
            if (v != null && v.contains("narrow")) {
                hits.add(new Hit(file + " chunk" + chunk, path, v));
            }
            return;
        }
        if (t instanceof CompoundTag) {
            CompoundTag c = (CompoundTag)t;
            for (String k : c.keySet()) {
                String p = k.matches("\\d+") ? path + ".#" + k : path + "." + k;
                walk(c.get(k), p, hits, file, chunk);
            }
        } else if (t instanceof ListTag) {
            ListTag<?> l = (ListTag<?>)t;
            for (int i = 0; i < l.size(); i++) {
                walk(l.get(i), path + "[]", hits, file, chunk);
            }
        }
    }
    
    static List<Hit> scanFile(Path p) throws Exception {
        List<Hit> hits = new ArrayList<>();
        byte[] all = Files.readAllBytes(p);
        if (all.length < 8192) return hits;
        
        for (int i = 0; i < 1024; i++) {
            int o = ((all[i*4]&0xFF)<<16)|((all[i*4+1]&0xFF)<<8)|(all[i*4+2]&0xFF);
            if (o == 0) continue;
            int pos = o * 4096;
            if (pos + 5 > all.length) continue;
            int len = ((all[pos]&0xFF)<<24)|((all[pos+1]&0xFF)<<16)|((all[pos+2]&0xFF)<<8)|(all[pos+3]&0xFF);
            if ((all[pos+4]&0xFF) != 2 || len < 2 || (long)pos + 4 + len > all.length) continue;
            
            Inflater inf = new Inflater();
            try {
                inf.setInput(all, pos + 5, len - 1);
                byte[] buf = new byte[1 << 21];
                int n = inf.inflate(buf);
                if (!inf.finished()) {
                    var bo = new java.io.ByteArrayOutputStream();
                    while (true) {
                        bo.write(buf, 0, n);
                        if (inf.finished()) break;
                        n = inf.inflate(buf);
                        if (n == 0) break;
                    }
                    buf = bo.toByteArray();
                    n = buf.length;
                }
                
                CompoundTag chunk = (CompoundTag) new NBTInputStream(new java.io.ByteArrayInputStream(buf, 0, n)).readTag(512).getTag();
                walk(chunk, "$", hits, p.getFileName().toString(), i);
            } catch (Exception e) {
            } finally {
                inf.end();
            }
        }
        return hits;
    }
    
    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Usage: java -cp nbt-6.1.jar:. NarrowScanner <world-path>");
            System.exit(1);
        }
        
        Path world = Path.of(args[0]);
        List<Path> dirs = new ArrayList<>();
        dirs.add(world.resolve("region"));
        dirs.add(world.resolve("entities"));
        
        Map<String, List<Hit>> byPath = new TreeMap<>();
        long total = 0;
        
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) continue;
            
            List<Path> files = new ArrayList<>();
            Files.list(dir).filter(p -> p.toString().endsWith(".mca")).forEach(files::add);
            
            for (Path f : files) {
                List<Hit> hits = scanFile(f);
                total += hits.size();
                for (Hit h : hits) {
                    byPath.computeIfAbsent(h.path, k -> new ArrayList<>()).add(h);
                }
            }
        }
        
        System.out.println("=== Narrow References by Path ===");
        for (var e : byPath.entrySet()) {
            System.out.println(e.getValue().size() + " × " + e.getKey());
            for (Hit h : e.getValue().subList(0, Math.min(3, e.getValue().size()))) {
                System.out.println("    " + h.file + " " + h.path + " = " + h.value);
            }
        }
        System.out.println("\nTOTAL: " + total + " narrow references");
        
        System.exit(total == 0 ? 0 : 1);
    }
}
