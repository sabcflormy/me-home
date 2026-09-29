package com.example.imnearhome;

/**
 * Реестр встроенных звуков (res/raw/builtin_N.ogg).
 * URI формата android.resource://com.example.imnearhome/raw/builtin_N
 * открывается MediaPlayer так же как любой другой URI.
 */
public class BuiltinSounds {

    public static final String PACKAGE = "com.example.imnearhome";

    public static class Sound {
        public final String name;   // название для UI
        public final String resName; // имя в res/raw/
        public Sound(String name, String resName) {
            this.name = name;
            this.resName = resName;
        }
        public String toUri() {
            return "android.resource://" + PACKAGE + "/raw/" + resName;
        }
    }

    // Список в том порядке, в котором покажем пользователю
    public static final Sound[] ALL = {
        new Sound("Звук 1",  "builtin_1"),
        new Sound("Звук 2",  "builtin_2"),
        new Sound("Звук 3",  "builtin_3"),
        new Sound("Звук 4",  "builtin_4"),
        new Sound("Звук 5",  "builtin_5"),
        new Sound("Звук 6",  "builtin_6"),
        new Sound("Звук 7",  "builtin_7"),
        new Sound("Звук 8",  "builtin_8"),
    };

    /** Возвращает название звука по URI или null если это не встроенный. */
    public static String nameForUri(String uri) {
        if (uri == null) return null;
        for (Sound s : ALL) {
            if (uri.equals(s.toUri())) return s.name;
        }
        return null;
    }

    public static boolean isBuiltin(String uri) {
        return nameForUri(uri) != null;
    }
}
