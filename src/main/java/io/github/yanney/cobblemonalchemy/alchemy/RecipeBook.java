package io.github.yanney.cobblemonalchemy.alchemy;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Le livre de recettes, lu dans data/cobblemonalchemy/recipes.json. Logique pure (aucune classe Minecraft),
 * entièrement préparée à l'avance : la même paire donne toujours le même résultat.
 */
public final class RecipeBook {
    /** Élément spécial : combiné à un autre élément, il en fait un Pokémon. */
    public static final String POKE_BALL = "pokeball";
    private static final String FILE = "/data/cobblemonalchemy/recipes.json";

    /** Un élément : nom affiché, objet qui l'illustre, blocs/objets qui le débloquent, Pokémon obtenu avec une Poké Ball. */
    public static final class Element {
        public String name;
        public String icon;
        public boolean start;
        /** Impossible à combiner : il faut trouver son bloc dans le monde. */
        @SerializedName("scan_only")
        public boolean scanOnly;
        /** Identifiants de blocs ou d'objets, ou étiquettes de blocs (« #minecraft:logs »). */
        public List<String> scan = List.of();
        public String pokemon;
        /** Mod qui fournit ce Pokémon ; sans lui, l'élément et ses recettes n'existent pas. */
        public String addon;
    }

    private static final class Data {
        Map<String, Element> elements;
        List<String> recipes;
        List<String> transforms;
    }

    private final Map<String, Element> elements;
    private final Map<String, String> recipes = new HashMap<>();
    private final Map<String, String> transforms = new LinkedHashMap<>();
    private static RecipeBook instance;

    private RecipeBook(Data data, Predicate<String> modLoaded) {
        elements = new LinkedHashMap<>(data.elements);
        for (String line : data.recipes) {
            String[] parts = parse(line);
            requireElement(parts[0], line);
            requireElement(parts[1], line);
            requireElement(parts[2], line);
            if (recipes.put(pair(parts[0], parts[1]), parts[2]) != null) {
                throw new IllegalArgumentException("Recette en double : " + line);
            }
        }
        elements.values().removeIf(e -> e.addon != null && !modLoaded.test(e.addon));
        recipes.entrySet().removeIf(r -> !elements.containsKey(r.getValue())
                || !elements.keySet().containsAll(List.of(r.getKey().split("\\+"))));
        for (String line : data.transforms) {
            String[] parts = parse(line);
            requireElement(parts[1], line);
            if (transforms.put(parts[0] + "+" + parts[1], parts[2]) != null) {
                throw new IllegalArgumentException("Transformation en double : " + line);
            }
        }
    }

    private void requireElement(String id, String line) {
        if (!elements.containsKey(id)) throw new IllegalArgumentException("Élément inconnu « " + id + " » dans : " + line);
    }

    private static String[] parse(String line) {
        String[] parts = line.split("[+=]");
        if (parts.length != 3) throw new IllegalArgumentException("Recette illisible : " + line);
        return parts;
    }

    public static synchronized RecipeBook get() {
        if (instance == null) {
            instance = read(FabricLoader.getInstance()::isModLoaded);
        }
        return instance;
    }

    /** Lit le livre pour ces mods installés. */
    public static RecipeBook read(Predicate<String> modLoaded) {
        try (InputStream in = RecipeBook.class.getResourceAsStream(FILE)) {
            if (in == null) throw new IOException("introuvable : " + FILE);
            Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
            return new RecipeBook(new Gson().fromJson(reader, Data.class), modLoaded);
        } catch (IOException e) {
            throw new IllegalStateException("Livre de recettes illisible", e);
        }
    }

    /** Clé d'une paire, identique dans les deux sens (eau+feu = feu+eau). */
    public static String pair(String a, String b) {
        return a.compareTo(b) <= 0 ? a + "+" + b : b + "+" + a;
    }

    public Element element(String id) {
        return elements.get(id);
    }

    public Collection<String> ids() {
        return elements.keySet();
    }

    /** Élément obtenu en combinant deux éléments, ou null si la paire ne donne rien. */
    public String combine(String a, String b) {
        return recipes.get(pair(a, b));
    }

    /** Pokémon transformé par un élément (Évoli + Eau = Aquali), ou null. */
    public String transform(String species, String element) {
        return transforms.get(species + "+" + element);
    }

    /** Transformations sous la forme « espèce+élément » → espèce. */
    public Map<String, String> transforms() {
        return transforms;
    }

    public Set<String> startingElements() {
        Set<String> set = new LinkedHashSet<>();
        elements.forEach((id, e) -> {
            if (e.start) set.add(id);
        });
        return set;
    }

    /** Tout ce qu'on peut obtenir par combinaisons seules à partir de ces éléments. */
    public Set<String> reachableFrom(Set<String> from) {
        Set<String> found = new LinkedHashSet<>(from);
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Map.Entry<String, String> r : recipes.entrySet()) {
                String[] in = r.getKey().split("\\+");
                if (found.contains(in[0]) && found.contains(in[1]) && found.add(r.getValue())) grew = true;
            }
        }
        return found;
    }
}
