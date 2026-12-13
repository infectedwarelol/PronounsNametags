package dev.jules.pronounsnametags.modules.Pronouns;

import dev.jules.pronounsnametags.storage.PlayerDataStore;
import org.bukkit.configuration.ConfigurationSection;

record PronounSelection(String optionId) {

    static final PronounSelection NONE = new PronounSelection("");

    static final PlayerDataStore.Codec<PronounSelection> CODEC = new PlayerDataStore.Codec<>() {

        @Override
        public PronounSelection create() {
            return NONE;
        }

        @Override
        public PronounSelection read(ConfigurationSection section) {
            String id = section.getString("pronouns", "");
            return id.isBlank() ? NONE : new PronounSelection(id.trim());
        }

        @Override
        public void write(PronounSelection value, ConfigurationSection section) {
            section.set("pronouns", value.optionId().isEmpty() ? null : value.optionId());
        }
    };

    boolean isEmpty() {
        return optionId.isEmpty();
    }
}
