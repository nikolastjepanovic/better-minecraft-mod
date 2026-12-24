package betterminecraft.jobs;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** All jobs there are. */
public final class JobTable {
    private static final String FILE = "/better-minecraft-mod/jobs.txt";
    private static final Map<String, Job> JOBS = load();
    private static final Map<Job.Type, List<Job>> BY_TYPE = new EnumMap<>(Job.Type.class);

    static {
        for (Job job : JOBS.values()) {
            BY_TYPE.computeIfAbsent(job.type, t -> new ArrayList<>()).add(job);
        }
    }

    private JobTable() {
    }

    /** Null if this version does not have the job. */
    public static Job get(String id) {
        return JOBS.get(id);
    }

    public static Collection<Job> all() {
        return Collections.unmodifiableCollection(JOBS.values());
    }

    public static List<Job> of(Job.Type type) {
        return Collections.unmodifiableList(BY_TYPE.get(type));
    }

    private static Map<String, Job> load() {
        Map<String, Job> jobs = new LinkedHashMap<>();
        try (InputStream in = JobTable.class.getResourceAsStream(FILE)) {
            if (in == null) {
                throw new IllegalStateException(FILE + " is missing from the mod jar");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            Job.Type type = null;
            Job.Goal goal = null;
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (line.startsWith("[")) {
                    String[] words = line.substring(1, line.length() - 1).toUpperCase(Locale.ROOT).split(" ");
                    type = Job.Type.valueOf(words[0]);
                    goal = Job.Goal.valueOf(words[1]);
                    continue;
                }
                String[] f = line.split("\\|", -1);
                if (f.length != 7) {
                    throw new IllegalStateException("Not a job: " + line);
                }
                Job job = new Job(type, goal, f[0], number(f[1]), f[2].isEmpty() ? 0 : number(f[2]), number(f[3]), f[4],
                    f[5].isEmpty() ? Job.Rule.NONE : Job.Rule.valueOf(f[5].toUpperCase(Locale.ROOT)), f[6]);
                if (jobs.put(job.id, job) != null) {
                    throw new IllegalStateException("Two jobs are the same: " + job.id);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return jobs;
    }

    private static int number(String text) {
        return text.isEmpty() ? 1 : Integer.parseInt(text);
    }
}
