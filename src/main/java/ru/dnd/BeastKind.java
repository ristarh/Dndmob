package ru.dnd;

/** Все монстры, духи и боссы. Ранг: 0=F ... 6=S. */
enum BeastKind {
    SPIDERLING("spiderling", "Паучонок", 0, 18, 3, 0.32, 0.55f, 0.8f, 0.6f, false),
    WOLFCUB("wolfcub", "Волчонок", 1, 24, 4, 0.34, 0.6f, 0.8f, 0.8f, false),
    SPIRIT_FIRE("spirit_fire", "Дух огня", 2, 50, 5, 0.32, 0.7f, 0.8f, 1.1f, false),
    SPIRIT_WATER("spirit_water", "Дух воды", 2, 60, 4, 0.30, 0.7f, 0.8f, 1.1f, false),
    SPIRIT_WIND("spirit_wind", "Дух ветра", 2, 45, 4, 0.40, 0.7f, 0.8f, 1.1f, false),
    SPIRIT_EARTH("spirit_earth", "Дух земли", 2, 80, 5, 0.26, 0.7f, 0.8f, 1.1f, false),
    SLIME_KING("slime_king", "Король слизней Бульк", 1, 100, 6, 0.24, 1.4f, 2.4f, 2.2f, true),
    BOAR("boar", "Кабан-исполин Клыкач", 2, 130, 8, 0.33, 1.7f, 2.2f, 2.2f, true),
    BAT("bat", "Ночной нетопырь Мрак", 2, 110, 7, 0.36, 1.6f, 1.6f, 2.4f, true),
    SPIDER("spider", "Арахна, Мать паутины", 3, 200, 9, 0.31, 2.0f, 2.8f, 1.8f, true),
    GOLEM("golem", "Древний голем Торгрим", 3, 300, 12, 0.22, 1.7f, 2.4f, 3.6f, true),
    TREANT("treant", "Энт-хранитель Корнедрев", 3, 260, 10, 0.21, 1.7f, 2.2f, 4.0f, true),
    SCORPION("scorpion", "Скорпион песков Ашт", 4, 240, 11, 0.30, 1.8f, 2.6f, 1.8f, true),
    FENRIR("fenrir", "Белый Фенрир", 4, 280, 13, 0.38, 2.0f, 2.4f, 2.6f, true),
    SERPENT("serpent", "Морской змей Ёрмунг", 5, 340, 13, 0.29, 1.8f, 2.4f, 3.0f, true),
    PHOENIX("phoenix", "Феникс Зарница", 5, 300, 12, 0.34, 1.8f, 2.2f, 2.8f, true),
    FROST_DRAGON("frost_dragon", "Ледяной дракон Сильфрида", 5, 420, 15, 0.30, 2.1f, 3.4f, 3.2f, true),
    BONE_DRAGON("bone_dragon", "Костяной дракон Некрос", 6, 480, 16, 0.29, 2.3f, 3.6f, 3.4f, true),
    DRAGON("dragon", "Багровый дракон Игнис", 6, 560, 18, 0.31, 2.5f, 3.8f, 3.8f, true);

    final String id, title;
    final int rank;
    final double health, damage, speed;
    final float scale, width, height;   // ширина и высота хитбокса уже с учётом масштаба
    final boolean boss;

    BeastKind(String id, String title, int rank, double health, double damage, double speed,
              float scale, float width, float height, boolean boss) {
        this.id = id; this.title = title; this.rank = rank; this.health = health; this.damage = damage;
        this.speed = speed; this.scale = scale; this.width = width; this.height = height; this.boss = boss;
    }

    static BeastKind of(String id) {
        for (BeastKind kind : values()) if (kind.id.equals(id)) return kind;
        return null;
    }

    boolean dragon() { return this == DRAGON || this == FROST_DRAGON || this == BONE_DRAGON; }
}
