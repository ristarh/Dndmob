package ru.dnd;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

enum Spell {
    FIRE("fire_staff", "Пламя", ParticleTypes.FLAME),
    ICE("ice_staff", "Ледяная буря", ParticleTypes.SNOWFLAKE),
    LIGHTNING("storm_staff", "Молния", ParticleTypes.ELECTRIC_SPARK),
    HEAL("life_staff", "Исцеление", ParticleTypes.HEART),
    WIND("wind_staff", "Порыв ветра", ParticleTypes.CLOUD),
    SHADOW("shadow_staff", "Теневой рывок", ParticleTypes.WITCH),
    EARTH("earth_staff", "Каменные шипы", ParticleTypes.COMPOSTER),
    LIGHT("light_staff", "Святой свет", ParticleTypes.END_ROD),
    BLOOD("blood_staff", "Кровавая жатва", ParticleTypes.CRIMSON_SPORE),
    POISON("poison_staff", "Ядовитое облако", ParticleTypes.ITEM_SLIME),
    METEOR("meteor_staff", "Метеор", ParticleTypes.LAVA),
    DEVOUR("devour_staff", "Поглощение", ParticleTypes.ITEM_SLIME),
    REWIND("time_staff", "Возврат во времени", ParticleTypes.REVERSE_PORTAL),
    ATOM("atom_staff", "Фиолетовый взрыв", ParticleTypes.DRAGON_BREATH),
    AEGIS("aegis_staff", "Щит реликвии", ParticleTypes.TOTEM_OF_UNDYING),
    STONE("stone_staff", "Каменное ядро", ParticleTypes.CRIT);

    final String item, title;
    final ParticleOptions particle;

    Spell(String item, String title, ParticleOptions particle) {
        this.item = item;
        this.title = title;
        this.particle = particle;
    }

    static Spell byRace(String race) {
        return switch (race) {
            case "snowelf" -> ICE;
            case "highelf", "dwarf" -> LIGHTNING;
            case "elf", "angel", "fairy" -> HEAL;
            case "darkelf", "vampire", "goblin" -> SHADOW;
            case "human", "wolf", "bunny", "neko" -> WIND;
            default -> FIRE;
        };
    }
}
