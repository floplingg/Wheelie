package dev.flop.wheelie;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class WheelieConfig {
	public static class Option {
		public String name;
		public int count;

		public Option(String name, int count) {
			this.name = name;
			this.count = count;
		}
	}

	public String mode = "squares"; // "squares" or "wheel"
	public String correctPrize = "5M";
	public String incorrectPrize = "1M";
	public List<Option> options = new ArrayList<>(List.of(new Option("5M", 1), new Option("1M", 3)));

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("wheelie.json");
	private static WheelieConfig instance;

	public static WheelieConfig get() {
		if (instance == null) load();
		return instance;
	}

	public static void load() {
		try {
			if (Files.exists(FILE)) {
				try (Reader r = Files.newBufferedReader(FILE)) {
					instance = GSON.fromJson(r, WheelieConfig.class);
				}
			}
		} catch (Exception e) {
			WheelieClient.LOGGER.warn("Could not read wheelie.json, using defaults", e);
		}
		if (instance == null) instance = new WheelieConfig();
		if (instance.options == null) instance.options = new ArrayList<>();
		while (instance.options.size() < 2) instance.options.add(new Option("Option " + (instance.options.size() + 1), 1));
		if (instance.correctPrize == null) instance.correctPrize = "5M";
		if (instance.incorrectPrize == null) instance.incorrectPrize = "1M";
		if (instance.mode == null) instance.mode = "squares";
	}

	public static void save() {
		if (instance == null) return;
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer w = Files.newBufferedWriter(FILE)) {
				GSON.toJson(instance, w);
			}
		} catch (Exception e) {
			WheelieClient.LOGGER.warn("Could not save wheelie.json", e);
		}
	}
}
