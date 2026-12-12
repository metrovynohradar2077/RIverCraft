package com.rivercraft.fishing;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CampaignQuestTest {
    public static void main(String[] args) throws Exception {
        if (CampaignQuest.ORDER.size() != 30 || new HashSet<>(CampaignQuest.ORDER).size() != 30)
            throw new AssertionError("Campaign must contain 30 unique quest IDs");
        for (int i = 0; i < CampaignQuest.ORDER.size(); i++) {
            String id = CampaignQuest.ORDER.get(i);
            if (CampaignQuest.index(id) != i || CampaignQuest.chapter(id) != i / 3 + 1)
                throw new AssertionError("Unstable quest order: " + id);
            String next = i + 1 < CampaignQuest.ORDER.size() ? CampaignQuest.ORDER.get(i + 1) : CampaignQuest.DONE;
            if (!CampaignQuest.next(id).equals(next)) throw new AssertionError("Broken quest transition: " + id);
        }
        if (CampaignQuest.CITIES.size() != 7) throw new AssertionError("Campaign must define seven story islands");
        for (String id : CampaignQuest.ORDER) {
            int city = CampaignQuest.cityIndex(id);
            if (city < 0 || city >= 7) throw new AssertionError("Invalid story island for " + id);
        }
        if (!CampaignQuest.SHIPS.equals(List.of("SH_HEATH", "SH_ROOK", "SH_GULL", "SH_NEREIDA")))
            throw new AssertionError("Watch order changed");
        Set<Integer> portraits = new HashSet<>();
        for (int table = 0; table < 4; table++) {
            List<Integer> group = CampaignQuest.GALLERY.get(CampaignQuest.SHIPS.get(table));
            if (group.size() != 4 || !CampaignQuest.validGalleryGroup(table, group.stream().mapToInt(Integer::intValue).toArray()))
                throw new AssertionError("Invalid gallery group " + table);
            for (int portrait : group) if (!portraits.add(portrait)) throw new AssertionError("Duplicate portrait " + portrait);
        }
        if (portraits.size() != 16 || !CampaignQuest.validWatch(new int[]{0,1,2,3}, new int[]{0,1,2})
            || CampaignQuest.validWatch(new int[]{0,2,1,3}, new int[]{0,1,2}))
            throw new AssertionError("Portrait or watch invariant failed");
        int selected=-1;
        for(int expected:new int[]{0,1,2,-1}){
            selected=CampaignQuest.nextWatchEvidence(selected);
            if(selected!=expected)throw new AssertionError("Inaccessible watch evidence "+expected);
        }
        int[] display=new int[16];java.util.Arrays.fill(display,-1);
        for(int table=0;table<4;table++){
            if(CampaignQuest.nextGalleryPortrait(table,0,display)!=-1)throw new AssertionError("Unowned portrait selected");
            for(int slot=0;slot<4;slot++){
                int portrait=CampaignQuest.nextGalleryPortrait(table,65535,display);
                if(portrait<0)throw new AssertionError("Could not fill table "+table+" slot "+slot);
                display[table*4+slot]=portrait;
            }
            if(!CampaignQuest.validGalleryGroup(table,java.util.Arrays.copyOfRange(display,table*4,table*4+4))
                || CampaignQuest.nextGalleryPortrait(table,65535,display)!=-1)throw new AssertionError("Completed table invalid");
        }
        int[] letters = {0, 5, 7, 11, 14, 17, 22};
        for (int i = 0; i < letters.length; i++)
            if (CampaignQuest.letter(CampaignQuest.ORDER.get(letters[i])) != i)
                throw new AssertionError("Letter allocation changed at " + i);
        int auditedKeys = auditCampaignLocalization();
        System.out.println("30 quests; HEATH -> ROOK -> GULL -> NEREIDA; 4 unique portrait groups; 7 letters; "
            + auditedKeys + " campaign localization keys verified in ru_ru.json & en_us.json.");
    }

    private static int auditCampaignLocalization() throws Exception {
        Path langDir = Path.of("src/main/resources/assets/rivercraft/lang");
        String ru = Files.readString(langDir.resolve("ru_ru.json"), StandardCharsets.UTF_8);
        String en = Files.readString(langDir.resolve("en_us.json"), StandardCharsets.UTF_8);
        Set<String> required = new HashSet<>();
        Set<String> endings = new HashSet<>();
        for (String q : CampaignQuest.ORDER) {
            String scene = CampaignQuest.completionDialog(q);
            if (scene.isEmpty() || !endings.add(scene) || scene.matches("D(?:0[3-9]|10)"))
                throw new AssertionError("Expected a distinct scene for " + q);
            required.add("campaign.rivercraft.dialog." + scene);
            required.add("campaign.rivercraft.adventure.history.dialog." + scene);
            String lq = q.toLowerCase(java.util.Locale.ROOT);
            required.add("campaign.rivercraft." + lq + ".title");
            required.add("campaign.rivercraft." + lq + ".objective");
            required.add("campaign.rivercraft." + lq + ".short");
            required.add("campaign.rivercraft." + lq + ".description");
        }
        for (int i = 1; i <= 7; i++) {
            required.add("campaign.rivercraft.l0" + i + ".title");
            required.add("campaign.rivercraft.l0" + i + ".text");
        }
        for (int i = 0; i < 7; i++) required.add("campaign.rivercraft.city." + i);
        for (int i = 0; i < CampaignQuest.CHAPTERS.size(); i++)
            required.add("campaign.rivercraft.adventure.chapter." + i);
        Pattern journalKey = Pattern.compile("\"(campaign\\.rivercraft\\.adventure\\.[A-Za-z0-9_.]+)\"\\s*:");
        for(String locale:List.of(ru,en)){
            var keys=journalKey.matcher(locale);
            while(keys.find())required.add(keys.group(1));
        }
        Pattern untranslated = Pattern.compile(
            "(?m)^\\s*\"campaign\\.rivercraft\\.(?:adventure\\.|q[0-9]|l[0-9]|p[0-9]|dialog\\.|city\\.|hud\\.|phase\\.)[^\\r\\n]*[\\p{IsCyrillic}]");
        if(untranslated.matcher(en).find())throw new AssertionError("Untranslated English journal text");
        Path srcDir = Path.of("src/main/java/com/rivercraft/fishing");
        Pattern literalKey = Pattern.compile("\"(campaign\\.rivercraft\\.[A-Za-z0-9_.-]+)\"");
        Pattern dialogCall = Pattern.compile("(?:complete\\([^;]*?,|dialog\\([^;]*?,)\\s*\"([A-Za-z0-9_]+)\"\\)");
        Pattern msgCall = Pattern.compile("message\\([^;]*?,\\s*\"([A-Za-z0-9_]+)\"\\)");
        try (var stream = Files.list(srcDir)) {
            for (Path p : stream.filter(f -> f.getFileName().toString().startsWith("Campaign") && f.toString().endsWith(".java")).toList()) {
                String src = Files.readString(p, StandardCharsets.UTF_8);
                Matcher mk = literalKey.matcher(src);
                while (mk.find()) {
                    String k = mk.group(1);
                    if (!k.endsWith(".") && !k.endsWith("_") && !k.endsWith(".l0") && !k.endsWith(".p")) required.add(k);
                }
                Matcher md = dialogCall.matcher(src);
                while (md.find()) {
                    String d = md.group(1);
                    if (!d.isEmpty()) required.add("campaign.rivercraft.dialog." + d);
                }
                Matcher mm = msgCall.matcher(src);
                while (mm.find()) {
                    String m = mm.group(1);
                    if (!m.isEmpty()) required.add("campaign.rivercraft.message." + m);
                }
            }
        }
        List<String> missing = new ArrayList<>();
        for (String key : required) {
            String quoted = "\"" + key + "\"";
            if (!ru.contains(quoted)) missing.add("ru_ru.json missing " + key);
            if (!en.contains(quoted)) missing.add("en_us.json missing " + key);
        }
        if (!missing.isEmpty()) {
            throw new AssertionError("Missing campaign localization keys:\n  " + String.join("\n  ", missing));
        }
        return required.size();
    }
}
