package ru.dnd;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Всё про расы и нейросеть. Файл config/dndmod_v7.json можно менять без пересборки. */
public class Config {
    public String provider = "openai";
    public String url = "http://localhost:11434/v1/chat/completions";
    public String model = "gemma3:4b";
    public String apiKey = "";
    public boolean blood = true;
    public boolean autoBuild = true;
    public String world = "Аниме-фэнтези мир Астерия. Много народов живут в своих городах и поселениях и не очень доверяют друг другу.";
    public Map<String, Race> races = new LinkedHashMap<>();

    static class Race {
        String title, city, village, ruler, place, values, speech, relations;
        double height;          // 1.0 = рост игрока
        boolean hostile;        // true: бойцы нападают, пока не договоришься
        boolean deathForMurder; // true: за убийство казнь, false: темница
        List<String> names;
        List<Ware> wares;
    }

    static class Ware {
        String title, item;
        int count, price, minPrice;
    }

    static Config load() {
        Path file = FMLPaths.CONFIGDIR.get().resolve("dndmod_v7.json");
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        try {
            if (Files.exists(file)) return gson.fromJson(Files.readString(file), Config.class);
            Config c = defaults();
            Files.writeString(file, gson.toJson(c));
            return c;
        } catch (IOException | RuntimeException e) {
            throw new RuntimeException("Ошибка в config/dndmod_v4.json: " + e.getMessage(), e);
        }
    }

    private static Config defaults() {
        Config c = new Config();
        c.add("human", "Люди", "Королевство Аркадия", "деревня Тихий Брод", "король Эдмунд III", 1.0, "land", false,
                "честь, закон, гильдии, выгода", "Живая речь, как у героев аниме про гильдию авантюристов.", "Торгуют со всеми, демонов боятся.",
                List.of("Лина", "Арен", "Мирра", "Роланд", "Клара", "Тео"), ware("Меч авантюриста", "minecraft:iron_sword", 1, 10, 7), ware("Свежий хлеб", "minecraft:bread", 8, 3, 2));
        c.add("elf", "Лесные эльфы", "Лесное королевство Сильванор", "посёлок Росистая Листва", "королева Аэлирия", 1.08, "land", false,
                "природа, память, изящество", "Вежливо и возвышенно, на «вы».", "Гномов считают грубиянами.",
                List.of("Лиэль", "Фаэрон", "Сильвия", "Элендил", "Нимэ", "Ариэн"), ware("Зачарованное яблоко", "minecraft:golden_apple", 1, 12, 8), ware("Лунные стрелы", "minecraft:spectral_arrow", 16, 6, 4));
        c.add("highelf", "Высшие эльфы", "Белый град Элиарион", "обитель Звёздный Сад", "императрица Селестрия", 1.12, "land", false,
                "знание, магия, порядок, чистота речи", "Учёно и надменно, любят длинные обороты.", "На остальных смотрят свысока.",
                List.of("Аурелия", "Кайлен", "Эстель", "Люмиэн", "Ивейн", "Тириан"), ware("Книга опыта", "minecraft:experience_bottle", 8, 12, 9), ware("Звёздная пыль", "minecraft:glowstone_dust", 8, 6, 4));
        c.add("snowelf", "Снежные эльфы", "Ледяной город Фростхейм", "стоянка Белый След", "король Иссарион", 1.06, "land", false,
                "стойкость, тишина, гостеприимство", "Спокойно и немногословно, сравнения со льдом и ветром.", "Осторожны с демонами и драконами.",
                List.of("Сниэль", "Хальдир", "Юки", "Эйрик", "Фрейя", "Нэль"), ware("Ледяные снежки", "minecraft:snowball", 16, 3, 2), ware("Синий лёд", "minecraft:blue_ice", 4, 8, 5));
        c.add("darkelf", "Тёмные эльфы", "Подземный город Нокстерра", "тайное убежище Глухой Грот", "матриарх Велисса", 1.05, "under", true,
                "тайна, клан, верность своим", "Тихо, холодно, коротко, с угрозой.", "Очень редкий народ, прячется. Светлых эльфов ненавидят.",
                List.of("Зираэль", "Векс", "Шиа", "Ноктис", "Иссара", "Мальрик"), ware("Теневой жемчуг", "minecraft:ender_pearl", 2, 16, 12), ware("Осколок эха", "minecraft:echo_shard", 1, 30, 22));
        c.add("dwarf", "Гномы", "Крепость Железный Пик", "шахтёрский посёлок Медная Жила", "тан Брогар Молотобой", 0.72, "under", false,
                "ремесло, золото, клятвы, эль", "Громко и ворчливо, клянутся бородой.", "Эльфов считают зазнайками.",
                List.of("Дагна", "Борин", "Хельга", "Торвальд", "Брунда", "Гимрик"), ware("Алмаз из глубин", "minecraft:diamond", 1, 20, 15), ware("Гномья кирка", "minecraft:iron_pickaxe", 1, 9, 6));
        c.add("neko", "Зверолюди-нэко", "Вольная Гавань Мяури", "рыбацкая деревня Усатая Бухта", "капитан-королева Тама", 0.92, "land", false,
                "свобода, семья, рыба, веселье", "Игриво, с «ня» и «мяу».", "Дружелюбны ко всем.",
                List.of("Мико", "Кай", "Рин", "Тора", "Нана", "Сора"), ware("Жареный лосось", "minecraft:cooked_salmon", 8, 4, 2), ware("Счастливая лапка", "minecraft:rabbit_foot", 1, 14, 9));
        c.add("kitsune", "Лисы-кицунэ", "Святилище-город Инари", "горная деревня Алый Клён", "девятихвостая госпожа Тамамо", 0.98, "land", false,
                "хитрость, традиции, долг", "Лукаво и учтиво, с загадками.", "Любят подшучивать над людьми.",
                List.of("Юдзуки", "Рэн", "Акари", "Харуто", "Саэ", "Кадзу"), ware("Талисман-фонарик", "minecraft:lantern", 4, 5, 3), ware("Золотая морковь", "minecraft:golden_carrot", 8, 8, 5));
        c.add("wolf", "Зверолюди-волки", "Стайный город Фенрир", "стоянка Серая Тропа", "вожак Ральф", 1.1, "land", false,
                "стая, охота, верность", "Прямо и коротко, «мы, стая».", "Не любят вампиров.",
                List.of("Аска", "Гаро", "Юна", "Фенн", "Сива", "Рольф"), ware("Жаркое", "minecraft:cooked_mutton", 8, 5, 3), ware("Поводок охотника", "minecraft:lead", 2, 6, 4));
        c.add("bunny", "Зверолюди-зайцы", "Цветущий град Морковный Холм", "деревня Клевер", "королева Усаги", 0.9, "land", false,
                "доброта, урожай, праздники", "Быстро и восторженно, часто переспрашивают.", "Боятся волков.",
                List.of("Момо", "Пип", "Усако", "Тоби", "Хана", "Руи"), ware("Морковный пирог", "minecraft:pumpkin_pie", 4, 4, 2), ware("Семена удачи", "minecraft:melon_seeds", 8, 3, 2));
        c.add("orc", "Орки", "Орочий стан Гарх-Дум", "кочевой лагерь Клык", "вождь Урзог", 1.18, "land", false,
                "сила, прямота, слово воина", "Рублеными простыми фразами, без обмана.", "Уважают гномов.",
                List.of("Шагра", "Горак", "Мурга", "Дрог", "Ульга", "Кразз"), ware("Орочий тесак", "dndmod:orc_cleaver", 1, 18, 13), ware("Вяленое мясо", "minecraft:cooked_beef", 8, 5, 3));
        c.add("goblin", "Гоблины", "Подземный рынок Гнилушка", "свалка-деревня Хлам", "король Шнырь Первый", 0.65, "under", false,
                "выгода, находки, хитрость", "Тараторят, говорят о себе в третьем лице.", "Все им не доверяют.",
                List.of("Зика", "Гриб", "Мизи", "Крюк", "Тыква", "Шуруп"), ware("Подозрительный порох", "minecraft:gunpowder", 8, 6, 3), ware("Найденные часы", "minecraft:clock", 1, 10, 5));
        c.add("demon", "Демоны", "Княжество Бездны", "форпост Пепел", "князь Азраэль", 1.15, "land", true,
                "сила, сделки, гордость", "Вальяжно и насмешливо, говорят загадками.", "Все их боятся.",
                List.of("Лилит", "Азгар", "Морра", "Кейн", "Эрис", "Ваал"), ware("Тотем второй жизни", "minecraft:totem_of_undying", 1, 40, 30), ware("Огненный стержень", "minecraft:blaze_rod", 2, 10, 7));
        c.add("vampire", "Вампиры", "Ночной град Кармилла", "поместье Чёрная Роза", "графиня Эржебет", 1.05, "land", true,
                "этикет, вечность, тайны", "Галантно и старомодно, с холодной улыбкой.", "Враждуют с волками и ангелами.",
                List.of("Камилла", "Влад", "Розалия", "Люциан", "Виола", "Дамиан"), ware("Алое зелье-яблоко", "minecraft:golden_apple", 1, 14, 10), ware("Шёлк теней", "minecraft:string", 16, 6, 4));
        c.add("dragon", "Драконорождённые", "Вулканическая цитадель Игнарис", "гнездовье Тёплый Камень", "владыка Рюдзин", 1.2, "land", true,
                "гордость, сокровища, честь", "Величественно и неторопливо.", "Считают себя старшим народом.",
                List.of("Рюка", "Игнис", "Саира", "Драко", "Тиамат", "Кагэ"), ware("Дыхание дракона", "minecraft:dragon_breath", 2, 18, 13), ware("Клинок дракона", "dndmod:dragon_blade", 1, 35, 26));
        c.add("angel", "Ангелы", "Небесный град Элизиум", "облачная часовня", "архонт Серафиэль", 1.14, "sky", true,
                "свет, милосердие, правосудие", "Мягко и торжественно, дают наставления.", "Не доверяют демонам.",
                List.of("Мириэль", "Уриэль", "Аниэль", "Рафаэль", "Селафи", "Кассиэль"), ware("Перо ангела", "minecraft:feather", 4, 8, 5), ware("Благословенное яблоко", "minecraft:golden_apple", 2, 18, 13));
        c.add("fairy", "Феи", "Цветочный двор Люмиры", "грибная поляна", "королева Титания", 0.6, "land", false,
                "игры, природа, обещания", "Звонко, шаловливо, любят обмен и рифмы без стихов.", "Обожают эльфов, боятся орков.",
                List.of("Пикси", "Пак", "Лума", "Оберин", "Ния", "Фин"), ware("Пыльца фей", "minecraft:glowstone_dust", 8, 5, 3), ware("Сладкий нектар", "minecraft:honey_bottle", 4, 6, 4));
        for (String id : new String[]{"orc", "goblin", "demon", "dragon"}) c.races.get(id).hostile = true;
        return c;
    }

    private static Ware ware(String title, String item, int count, int price, int minPrice) {
        Ware w = new Ware();
        w.title = title; w.item = item; w.count = count; w.price = price; w.minPrice = minPrice;
        return w;
    }

    private void add(String id, String title, String city, String village, String ruler, double height, String place,
                     boolean death, String values, String speech, String relations, List<String> names, Ware... wares) {
        Race r = new Race();
        r.title = title; r.city = city; r.village = village; r.ruler = ruler; r.height = height; r.place = place;
        r.deathForMurder = death; r.values = values; r.speech = speech; r.relations = relations;
        r.names = names; r.wares = List.of(wares);
        races.put(id, r);
    }
}
