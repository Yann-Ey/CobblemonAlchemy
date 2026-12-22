package io.github.yanney.cobblemonalchemy.alchemy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Noms français des espèces, lus dans les traductions de Cobblemon : ils servent quelle que soit la langue du jeu,
 * et aussi côté serveur, qui ne charge aucune traduction.
 */
public final class FrenchNames {
    private static final String PREFIX = "cobblemon.species.", SUFFIX = ".name";
    private static Map<String, String> names;

    private FrenchNames() {}

    /** Le nom français d'une espèce à partir de son nom anglais, ou le nom reçu s'il est inconnu (add-on). */
    public static String of(String englishName) {
        if (names == null) names = load();
        return names.getOrDefault(key(englishName), englishName);
    }

    /** « Mr. Mime » → « mrmime », comme dans les clés de traduction de Cobblemon. */
    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static Map<String, String> load() {
        Map<String, String> map = new HashMap<>();
        try {
            JsonObject en = lang("en_us"), fr = lang("fr_fr");
            for (String k : fr.keySet()) {
                if (!k.startsWith(PREFIX) || !k.endsWith(SUFFIX)) continue;
                String french = fr.get(k).getAsString();
                map.put(key(k.substring(PREFIX.length(), k.length() - SUFFIX.length())), french);
                if (en.has(k)) map.put(key(en.get(k).getAsString()), french);
            }
        } catch (Exception e) {
            CobblemonAlchemy.LOGGER.warn("Noms français des Pokémon illisibles : noms anglais gardés", e);
        }
        return map;
    }

    private static JsonObject lang(String code) throws IOException {
        Path path = FabricLoader.getInstance().getModContainer("cobblemon")
                .flatMap(mod -> mod.findPath("assets/cobblemon/lang/" + code + ".json"))
                .orElseThrow(() -> new IOException("langue " + code + " absente de Cobblemon"));
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
