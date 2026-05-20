package net.benjaminurquhart.legible;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

public class Main {
	
	private static final Pattern FORBIDDEN = Pattern.compile("[<>:\"/\\\\|?*]");
	
	//public static boolean COLORLESS = false, PRINT_SINGLE = false;

	public static void main(String[] args) throws Exception {
		/*
		if(!COLORLESS) {
			System.out.print(ANSI.RESET);
		}*/
		
		//"C:\\Program Files (x86)\\Steam\\steamapps\\common\\In Stars And Time"
		//"C:\\Program Files (x86)\\Steam\\steamapps\\content\\app_1677310\\depot_1677311"
		//"C:\\Users\\benja\\Downloads\\Dwellers Empty Path"
		
		/*
		if(PRINT_SINGLE) {
			
			JSONObject map = game.getMap(24);
			JSONArray event = map.getJSONArray("events").getJSONObject(1).getJSONArray("pages").getJSONObject(1).getJSONArray("list");
			
			game.stringifyCommands(event, 24, true).forEach(line -> System.out.printf("%s%s\n", line, ANSI.RESET));
			
			return;
		}*/
		
		if (args.length < 2)
		{
			System.out.print("Usage: LegibleMV [input path] [output path]\n");
			return;
		}

		// Dump game from first CLI argument to directory from second CLI argument
		// (first argument should point to the folder that contains "data", "js", etc. subdirectories - meaning the www folder for a normal compiled RMMV game [not encrypted OMORI!], project root for an RMMV editor project, or www_playtest_[hash] for OMORI decrypted by OneLoader)
		LegibleMV game = new LegibleMV(args[0]);
		dump(game, new File(args[1]), args[0]);
	}
	
	private static void dump(LegibleMV game, File base, String gameFolder) throws Exception {
		
		if(!base.exists()) {
			base.mkdirs();
		}
		
		File common = new File(base, "common");
		if(!common.exists()) {
			common.mkdirs();
		}
		
		File mapFolder = new File(base, "map");
		if(!mapFolder.exists()) {
			mapFolder.mkdirs();
		}
		
		File troopFolder = new File(base, "troop");
		if(!troopFolder.exists()) {
			troopFolder.mkdirs();
		}
		
		List<String> lines = new ArrayList<>();
		int length = game.common().length();
		JSONObject event;
		String trigger;
		int triggerVal;
		for(int i = 0; i < length; i++) {
			lines.clear();
			event = game.common(i);
			if(event != null) {
				
				try {
					System.out.printf("%d %s\n", i, event.getString("name"));
					lines.add(event.getString("name"));
					
					triggerVal = event.getInt("trigger");
					switch(triggerVal) {
					case 0: trigger = "None"; break;
					case 1: trigger = "Autorun"; break;
					case 2: trigger = "Parallel"; break;
					default: trigger = "UNKNOWN_" + triggerVal;
					}
					if(triggerVal > 0) {
						int switchId = event.optInt("switch", event.getInt("switchId"));
						trigger = String.format("%s (%d %s)", trigger, switchId, game.switches(switchId));
					}
					lines.add("Trigger: " + trigger);
					lines.add("");
					
					JSONArray commands = event.getJSONArray("list");
					lines.addAll(game.stringifyCommands(commands, false));
				}
				catch(Exception e) {
					e.printStackTrace();
					lines.add("");
					lines.add("ERROR " + e);
					lines.add(event.toString());
				}
				
				Files.write(Path.of(common.getAbsolutePath(), String.format("CE%s_%s.txt", i, FORBIDDEN.matcher(event.getString("name")).replaceAll("_"))), lines);
			}
		}
		
		List<String> conditions = new ArrayList<>();
		JSONArray troops = game.troops(), pages;
		JSONObject page, conds, actor;
		File troopEventFolder;
		int turnA, turnB;
		StringBuilder turnStr = new StringBuilder();
		for(int i = 1; i < troops.length(); i++) {
			if(troops.get(i) instanceof JSONObject troop) {
				pages = troop.getJSONArray("pages");
				troopEventFolder = new File(troopFolder, String.format("%d_%s", i, FORBIDDEN.matcher(troop.getString("name")).replaceAll("_")));
				if(!troopEventFolder.exists()) {
					troopEventFolder.mkdirs();
				}
				System.out.printf("%d %s\n", i, troop.getString("name"));
				for(int j = 0; j < pages.length(); j++) {
					page = pages.getJSONObject(j);
					conds = page.getJSONObject("conditions");
					conditions.clear();
					lines.clear();
					
					if(conds.getBoolean("turnEnding")) {
						conditions.add("Turn End");
					}
					if(conds.getBoolean("turnValid")) {
						turnA = conds.getInt("turnA");
						turnB = conds.getInt("turnB");
						
						turnStr.delete(0, turnStr.length());
						turnStr.append("Turn ");
						
						if(turnA == 0 && turnB == 0) {
							turnStr.append(0);
						}
						else {
							if(turnA > 0) {
								turnStr.append(turnA);
							}
							if(turnB > 0) {
								if(turnA > 0) {
									turnStr.append(" + ");
								}
								turnStr.append(turnB);
								turnStr.append(" * X");
							}
						}
						conditions.add(turnStr.toString());
					}
					if(conds.getBoolean("enemyValid")) {
						conditions.add(String.format("Enemy HP (%d) <= %d%%", conds.getInt("enemyIndex") + 1, conds.getInt("enemyHp")));
					}
					if(conds.getBoolean("actorValid")) {
						actor = game.actors().getJSONObject(conds.getInt("actorId"));
						conditions.add(String.format("%04d %s <= %d%%", actor.getInt("id"), actor.getString("name"), conds.getInt("actorHp")));
					}
					if(conds.getBoolean("switchValid")) {
						conditions.add(String.format("{%s}", game.getSwitchFormatted(conds.getInt("switchId"))));
					}
					
					if(conditions.isEmpty()) {
						lines.add("Condition: Don't Run");
					}
					else {
						lines.add("Condition: " + conditions);
					}
					
					switch(page.getInt("span")) {
					case 0: lines.add("Span: Battle"); break;
					case 1: lines.add("Span: Turn"); break;
					case 2: lines.add("Span: Moment"); break;
					default: lines.add("Span: UNKNOWN_" + page.getInt("span"));
					}
					
					lines.add("");
					lines.addAll(game.stringifyCommands(page.getJSONArray("list"), false));
					Files.write(Path.of(troopEventFolder.getAbsolutePath(), String.format("page_%d.txt", j + 1)), lines);
				}
			}
		}
		
		JSONArray infos = game.mapinfo(), events;
		int mapCount = infos.length()-1;
		int _mapsLoaded = 0;
		JSONObject map;
		File mapEventFolder;
		for(int i = 1; _mapsLoaded < mapCount && i < 1000; i++) {
			if(infos.get(i) instanceof JSONObject info) {
				if (Files.notExists(Path.of(gameFolder, "data", String.format("Map%03d", i) + ".json")))
				{
					System.out.print("No map with ID " + i + "\n");
					continue;
				}
				map = game.getMap(i);
				_mapsLoaded++;
				events = map.getJSONArray("events");
				mapEventFolder = new File(mapFolder, String.format("%d_%s", i, FORBIDDEN.matcher(info.getString("name")).replaceAll("_")));
				if(!mapEventFolder.exists()) {
					mapEventFolder.mkdirs();
				}
				System.out.printf("%d %s\n", i, info.getString("name"));
				for(int j = 1; j < events.length(); j++) {
					if(events.get(j) instanceof JSONObject ev) {
						pages = ev.getJSONArray("pages");
						for(int k = 0; k < pages.length(); k++) {
							page = pages.getJSONObject(k);
							
							// TODO: write event conditions and other parameters
							Files.write(
									Path.of(
											mapEventFolder.getAbsolutePath(), 
											String.format("EV%03d_%s_%d.txt", j, FORBIDDEN.matcher(ev.getString("name")).replaceAll("_"), k + 1)
									), 
									game.stringifyCommands(page.getJSONArray("list"), i, false)
							);
						}
					}
				}
			}
		}
	}
}
