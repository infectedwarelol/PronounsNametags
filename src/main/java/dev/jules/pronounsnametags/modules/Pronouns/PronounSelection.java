package dev.jules.pronounsnametags.modules.Pronouns;

import dev.jules.pronounsnametags.storage.PlayerDataStore;
import org.bukkit.configuration.ConfigurationSection;

record PronounSelection(String optionId, String custom) {

    static final PronounSelection NONE = new PronounSelection("", "");

    static final PlayerDataStore.Codec<PronounSelection> CODEC = new PlayerDataStore.Codec<>() {

        @Override
        public PronounSelection create() {
            return NONE;
        }

        @Override
        public PronounSelection read(ConfigurationSection section) {
            String id = section.getString("pronouns", "").trim();
            String custom = section.getString("custom-pronouns", "").trim();
            return id.isEmpty() && custom.isEmpty() ? NONE : new PronounSelection(id, custom);
        }

        @Override
        public void write(PronounSelection value, ConfigurationSection section) {
            section.set("pronouns", value.optionId().isEmpty() ? null : value.optionId());
            section.set("custom-pronouns", value.custom().isEmpty() ? null : value.custom());
        }
    };

    static PronounSelection option(String optionId) {
        return new PronounSelection(optionId, "");
    }

    static PronounSelection custom(String text) {
        return new PronounSelection("", text);
    }

    boolean isEmpty() {
        return optionId.isEmpty() && custom.isEmpty();
    }

    boolean isCustom() {
        return !custom.isEmpty();
    }
}
