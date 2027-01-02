package ru.dnd;

import com.google.gson.Gson;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** То, что сохраняется вместе с миром: города, память NPC, розыск и темницы. */
class State {
    Map<String, City> cities = new HashMap<>();
    Map<String, List<Ai.Msg>> memory = new HashMap<>();
    /** игрок -> раса города, где его ищут */
    Map<String, String> wanted = new HashMap<>();
    Map<String, Prisoner> prisoners = new HashMap<>();

    /** "игрок|раса": с этим народом перемирие */
    Set<String> truce = new HashSet<>();
    Map<String, Quest> quests = new HashMap<>();

    Set<String> learned = new HashSet<>();                 // "игрок|SPELL"
    Map<String, Integer> reputation = new HashMap<>();     // "игрок|раса"
    Map<String, Integer> relations = new HashMap<>();      // "раса|раса"
    Map<String, Integer> demand = new HashMap<>();         // "раса|товар"
    long day;
    Map<String, String> classes = new HashMap<>();
    Kingdoms.Realm realm;  // жадные королевства
    Mega mega;             // стройка великой столицы
    List<Mega> megaQueue = new ArrayList<>();
    Mega crypt;            // древние катакомбы
    int autoStep;          // сколько мест уже построено само
    Map<String, Integer> guild = new HashMap<>();          // игрок -> выполненные задания
    Map<String, List<Fam>> familiars = new HashMap<>();
    Map<String, Integer> bossKills = new HashMap<>();
    Map<String, Long> summonReady = new HashMap<>();
    Map<String, String> cults = new HashMap<>();
    Map<String, Integer> lessons = new HashMap<>();
    Map<String, Long> lessonDay = new HashMap<>();
    Map<String, Order> orders = new HashMap<>();           // заказ у кузнеца
    Map<String, Long> service = new HashMap<>();           // игрок на службе -> день последней платы

    static class Mega { int x, y, z, step, top, houses; String race; }
    static class Quest { String race, text, target; boolean kill; int count, progress, reward; }
    static class City { int x, y, z, jailZ, jailX, r = 17; }
    static class Fam { String kind; int level = 1, xp; }
    static class Order { String sword; long ready; }
    static class Prisoner { String race; long until; }

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("dndmod_state.json");
    }

    static State load(MinecraftServer server) {
        try {
            if (Files.exists(file(server))) return new Gson().fromJson(Files.readString(file(server)), State.class);
        } catch (IOException | RuntimeException e) {
            System.err.println("[dndmod] не прочитал сохранение: " + e);
        }
        return new State();
    }

    void save(MinecraftServer server) {
        try {
            Files.writeString(file(server), new Gson().toJson(this));
        } catch (IOException e) {
            System.err.println("[dndmod] не сохранил: " + e);
        }
    }
}
