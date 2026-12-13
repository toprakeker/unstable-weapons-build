package com.toprakeker.unstableweapons.common.global;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The immortal players list behind /oconfig immortality add|remove|list, on a plain uuid -> name map (the platforms
 * persist it in the ArsenalState "global" section). Names are only for display and for removing offline players.
 */
public final class ImmortalList {

    public record Result(boolean ok, String message) {
    }

    private ImmortalList() {
    }

    public static Result add(Map<String, String> list, String uuid, String name) {
        if (list.containsKey(uuid)) {
            list.put(uuid, name); // refresh the name
            return new Result(false, name + " is already immortal");
        }
        list.put(uuid, name);
        return new Result(true, name + " is now immortal");
    }

    /** @param who a stored name (case-insensitive) or uuid */
    public static Result remove(Map<String, String> list, String who) {
        String key = find(list, who);
        if (key == null) return new Result(false, who + " is not immortal");
        String name = list.remove(key);
        return new Result(true, name + " is no longer immortal");
    }

    /** @return the uuid key for a stored name or uuid, or null */
    public static String find(Map<String, String> list, String who) {
        if (who == null) return null;
        if (list.containsKey(who)) return who;
        for (Map.Entry<String, String> e : list.entrySet()) {
            if (e.getValue() != null && e.getValue().equalsIgnoreCase(who)) return e.getKey();
            if (e.getKey().equalsIgnoreCase(who)) return e.getKey();
        }
        return null;
    }

    public static String describe(Map<String, String> list) {
        if (list.isEmpty()) return "No immortal players";
        return "Immortal players (" + list.size() + "): " + String.join(", ", names(list));
    }

    /** Sorted names, for list output and tab completion of remove. */
    public static List<String> names(Map<String, String> list) {
        List<String> out = new ArrayList<>();
        for (String n : list.values()) if (n != null) out.add(n);
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }
}
