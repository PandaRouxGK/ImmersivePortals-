package qouteall.imm_ptl.core.platform_specific;

import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Optional;

/**
 * Early loader-agnostic mod & version inspection safe to invoke inside
 * {@link org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin}
 * before mod entrypoints or ServiceLoader providers are initialized.
 * <p>
 * Uses reflection so {@code :common} compiles with zero compile-time dependency
 * on Fabric Loader, NeoForge FML, or MinecraftForge FML.
 */
public final class EarlyPlatformCheck {
    private static final String MOD_ID = "immersive_portals";

    private EarlyPlatformCheck() {
    }

    public static boolean isModLoaded(String modId) {
        if (isFabricEnvironment()) {
            return fabricIsModLoaded(modId);
        }
        if (isNeoForgeEnvironment()) {
            return neoforgeIsModLoaded(modId);
        }
        if (isForgeEnvironment()) {
            return forgeIsModLoaded(modId);
        }
        return false;
    }

    public static Optional<String> getModVersion(String modId) {
        if (isFabricEnvironment()) {
            return fabricGetModVersion(modId);
        }
        if (isNeoForgeEnvironment()) {
            return neoforgeGetModVersion(modId);
        }
        if (isForgeEnvironment()) {
            return forgeGetModVersion(modId);
        }
        return Optional.empty();
    }

    private static boolean isFabricEnvironment() {
        try {
            Class.forName("net.fabricmc.loader.api.FabricLoader", false, EarlyPlatformCheck.class.getClassLoader());
            return true;
        }
        catch (ClassNotFoundException e) {
            return false;
        }
    }

    private static boolean isNeoForgeEnvironment() {
        try {
            Class.forName("net.neoforged.fml.loading.LoadingModList", false, EarlyPlatformCheck.class.getClassLoader());
            return true;
        }
        catch (ClassNotFoundException e) {
            return false;
        }
    }

    private static boolean isForgeEnvironment() {
        try {
            Class.forName("net.minecraftforge.fml.loading.LoadingModList", false, EarlyPlatformCheck.class.getClassLoader());
            return true;
        }
        catch (ClassNotFoundException e) {
            return false;
        }
    }

    private static boolean fabricIsModLoaded(String modId) {
        try {
            Class<?> loaderCls = Class.forName("net.fabricmc.loader.api.FabricLoader");
            Object loader = loaderCls.getMethod("getInstance").invoke(null);
            return (Boolean) loaderCls.getMethod("isModLoaded", String.class).invoke(loader, modId);
        }
        catch (Throwable e) {
            return false;
        }
    }

    private static Optional<String> fabricGetModVersion(String modId) {
        try {
            Class<?> loaderCls = Class.forName("net.fabricmc.loader.api.FabricLoader");
            Object loader = loaderCls.getMethod("getInstance").invoke(null);
            Optional<?> container = (Optional<?>) loaderCls.getMethod("getModContainer", String.class).invoke(loader, modId);
            if (container.isEmpty()) {
                return Optional.empty();
            }
            Object metadata = container.get().getClass().getMethod("getMetadata").invoke(container.get());
            Object version = metadata.getClass().getMethod("getVersion").invoke(metadata);
            Method getFriendly = version.getClass().getMethod("getFriendlyString");
            return Optional.ofNullable((String) getFriendly.invoke(version));
        }
        catch (Throwable e) {
            return Optional.empty();
        }
    }

    private static boolean neoforgeIsModLoaded(String modId) {
        String normalized = normalizeNeoForgeModId(modId);
        try {
            Class<?> listCls = Class.forName("net.neoforged.fml.loading.LoadingModList");
            Object list = listCls.getMethod("get").invoke(null);
            if (list == null) {
                return false;
            }
            Object file = listCls.getMethod("getModFileById", String.class).invoke(list, normalized);
            return file != null;
        }
        catch (Throwable e) {
            return false;
        }
    }

    private static Optional<String> neoforgeGetModVersion(String modId) {
        String normalized = normalizeNeoForgeModId(modId);
        try {
            Class<?> listCls = Class.forName("net.neoforged.fml.loading.LoadingModList");
            Object list = listCls.getMethod("get").invoke(null);
            if (list == null) {
                return Optional.empty();
            }
            Object modFileInfo = listCls.getMethod("getModFileById", String.class).invoke(list, normalized);
            if (modFileInfo == null) {
                return Optional.empty();
            }
            Object modsObj = modFileInfo.getClass().getMethod("getMods").invoke(modFileInfo);
            if (modsObj instanceof Iterable<?> mods) {
                for (Object modInfo : mods) {
                    String id = (String) modInfo.getClass().getMethod("getModId").invoke(modInfo);
                    if (normalized.equals(id)) {
                        Object version = modInfo.getClass().getMethod("getVersion").invoke(modInfo);
                        return Optional.ofNullable(version != null ? version.toString() : null);
                    }
                }
            }
            Object ver = modFileInfo.getClass().getMethod("versionString").invoke(modFileInfo);
            return Optional.ofNullable(ver != null ? ver.toString() : null);
        }
        catch (Throwable e) {
            return Optional.empty();
        }
    }

    private static boolean forgeIsModLoaded(String modId) {
        String normalized = normalizeForgeModId(modId);
        try {
            Class<?> listCls = Class.forName("net.minecraftforge.fml.loading.LoadingModList");
            Object file = listCls.getMethod("getModFileById", String.class).invoke(null, normalized);
            return file != null;
        }
        catch (Throwable e) {
            return false;
        }
    }

    private static Optional<String> forgeGetModVersion(String modId) {
        String normalized = normalizeForgeModId(modId);
        try {
            Class<?> listCls = Class.forName("net.minecraftforge.fml.loading.LoadingModList");
            Object modFileInfo = listCls.getMethod("getModFileById", String.class).invoke(null, normalized);
            if (modFileInfo == null) {
                return Optional.empty();
            }
            Object modsObj = modFileInfo.getClass().getMethod("getMods").invoke(modFileInfo);
            if (modsObj instanceof Iterable<?> mods) {
                for (Object modInfo : mods) {
                    String id = (String) modInfo.getClass().getMethod("getModId").invoke(modInfo);
                    if (normalized.equals(id)) {
                        Object version = modInfo.getClass().getMethod("getVersion").invoke(modInfo);
                        return Optional.ofNullable(version != null ? version.toString() : null);
                    }
                }
            }
            Object ver = modFileInfo.getClass().getMethod("versionString").invoke(modFileInfo);
            return Optional.ofNullable(ver != null ? ver.toString() : null);
        }
        catch (Throwable e) {
            return Optional.empty();
        }
    }

    public static String normalizeForgeModId(String modId) {
        if ("iportal".equals(modId) || "imm_ptl_core".equals(modId) || "immersive_portals_core".equals(modId)) {
            return MOD_ID;
        }
        return modId;
    }

    public static String normalizeNeoForgeModId(String modId) {
        return normalizeForgeModId(modId);
    }

    /**
     * Evaluates space-separated version bounds such as {@code ">=1.11.0 <1.13.0"}.
     * Handles Modrinth/NeoForge/Fabric suffixes like {@code "1.11.7+26.3-neoforge"} or {@code "1.12.3-beta.1+mc26.3"}.
     */
    public static boolean isVersionInRange(@Nullable String version, String rangeSpec) {
        if (version == null || version.isBlank() || rangeSpec == null || rangeSpec.isBlank()) {
            return false;
        }
        ParsedVersion actual = ParsedVersion.parse(version);
        if (actual == null) {
            return false;
        }
        for (String rawTerm : rangeSpec.trim().split("\\s+")) {
            if (rawTerm.isEmpty()) {
                continue;
            }
            String op;
            String boundStr;
            if (rawTerm.startsWith(">=") || rawTerm.startsWith("<=") || rawTerm.startsWith("==")) {
                op = rawTerm.substring(0, 2);
                boundStr = rawTerm.substring(2);
            }
            else if (rawTerm.startsWith(">") || rawTerm.startsWith("<") || rawTerm.startsWith("=")) {
                op = rawTerm.substring(0, 1);
                boundStr = rawTerm.substring(1);
            }
            else {
                op = "=";
                boundStr = rawTerm;
            }
            ParsedVersion bound = ParsedVersion.parse(boundStr);
            if (bound == null) {
                return false;
            }
            int cmp = actual.compareTo(bound);
            boolean ok = switch (op) {
                case ">=" -> cmp >= 0;
                case "<=" -> cmp <= 0;
                case ">" -> cmp > 0;
                case "<" -> cmp < 0;
                case "=", "==" -> cmp == 0;
                default -> false;
            };
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    /**
     * Compares two semantic version strings (ignoring build metadata after {@code '+'}).
     * Returns {@code null} if either string cannot be parsed.
     */
    public static @Nullable Integer compareVersions(@Nullable String a, @Nullable String b) {
        ParsedVersion va = ParsedVersion.parse(a);
        ParsedVersion vb = ParsedVersion.parse(b);
        if (va == null || vb == null) {
            return null;
        }
        return va.compareTo(vb);
    }

    /**
     * Extracts numeric {@code major.minor.patch} components if present.
     */
    public static int @Nullable [] parseMajorMinorPatch(@Nullable String version) {
        ParsedVersion parsed = ParsedVersion.parse(version);
        if (parsed == null) {
            return null;
        }
        return new int[]{parsed.major, parsed.minor, parsed.patch};
    }

    private record ParsedVersion(int major, int minor, int patch, @Nullable String preRelease)
        implements Comparable<ParsedVersion> {

        static @Nullable ParsedVersion parse(@Nullable String raw) {
            if (raw == null) {
                return null;
            }
            String s = raw.trim();
            if (s.isEmpty() || s.startsWith("${")) {
                return null;
            }
            // Strip build metadata (+...)
            int plus = s.indexOf('+');
            if (plus >= 0) {
                s = s.substring(0, plus);
            }
            // Split pre-release (-...)
            String pre = null;
            int dash = s.indexOf('-');
            if (dash >= 0) {
                pre = s.substring(dash + 1);
                s = s.substring(0, dash);
            }
            String[] parts = s.split("\\.");
            if (parts.length < 1 || parts.length > 4) {
                return null;
            }
            try {
                int major = Integer.parseInt(parts[0]);
                int minor = parts.length >= 2 ? Integer.parseInt(parts[1]) : 0;
                int patch = parts.length >= 3 ? Integer.parseInt(parts[2]) : 0;
                return new ParsedVersion(major, minor, patch, pre);
            }
            catch (NumberFormatException e) {
                return null;
            }
        }

        @Override
        public int compareTo(ParsedVersion o) {
            int c = Integer.compare(this.major, o.major);
            if (c != 0) return c;
            c = Integer.compare(this.minor, o.minor);
            if (c != 0) return c;
            c = Integer.compare(this.patch, o.patch);
            if (c != 0) return c;
            // SemVer: release (null preRelease) > pre-release
            if (this.preRelease == null && o.preRelease == null) return 0;
            if (this.preRelease == null) return 1;
            if (o.preRelease == null) return -1;
            return comparePreRelease(this.preRelease, o.preRelease);
        }

        private static int comparePreRelease(String a, String b) {
            String[] pa = a.split("\\.");
            String[] pb = b.split("\\.");
            int len = Math.min(pa.length, pb.length);
            for (int i = 0; i < len; i++) {
                boolean aNum = isDigits(pa[i]);
                boolean bNum = isDigits(pb[i]);
                int c;
                if (aNum && bNum) {
                    c = Integer.compare(Integer.parseInt(pa[i]), Integer.parseInt(pb[i]));
                }
                else if (aNum != bNum) {
                    c = aNum ? -1 : 1;
                }
                else {
                    c = pa[i].compareTo(pb[i]);
                }
                if (c != 0) return c;
            }
            return Integer.compare(pa.length, pb.length);
        }

        private static boolean isDigits(String s) {
            if (s.isEmpty()) return false;
            for (int i = 0; i < s.length(); i++) {
                if (!Character.isDigit(s.charAt(i))) return false;
            }
            return true;
        }
    }
}
