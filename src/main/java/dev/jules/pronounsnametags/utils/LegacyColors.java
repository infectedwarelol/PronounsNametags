package dev.jules.pronounsnametags.utils;

final class LegacyColors {

    private static final String CODES = "0123456789abcdefklmnor";
    private static final int FIRST_DECORATION = 16;
    private static final int RESET = 21;
    private static final int HEX_LENGTH = 6;
    private static final String[] TAGS = {
            "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
            "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white",
            "obfuscated", "bold", "strikethrough", "underlined", "italic", "reset"
    };

    private LegacyColors() {
    }

    static String toMiniMessage(String input) {
        if (input == null || input.indexOf('&') < 0) {
            return input;
        }
        StringBuilder output = new StringBuilder(input.length() + 16);
        boolean decorated = false;
        int length = input.length();
        for (int index = 0; index < length; index++) {
            char current = input.charAt(index);
            if (current != '&' || index + 1 >= length) {
                output.append(current);
                continue;
            }
            char next = input.charAt(index + 1);
            if (next == '#' && isHex(input, index + 2)) {
                appendReset(output, decorated);
                decorated = false;
                output.append("<#").append(input, index + 2, index + 2 + HEX_LENGTH).append('>');
                index += 1 + HEX_LENGTH;
                continue;
            }
            int code = CODES.indexOf(Character.toLowerCase(next));
            if (code < 0) {
                output.append(current);
                continue;
            }
            if (code < FIRST_DECORATION) {
                appendReset(output, decorated);
                decorated = false;
            } else {
                decorated = code != RESET;
            }
            output.append('<').append(TAGS[code]).append('>');
            index++;
        }
        return output.toString();
    }

    private static void appendReset(StringBuilder output, boolean decorated) {
        if (decorated) {
            output.append("<reset>");
        }
    }

    private static boolean isHex(String input, int start) {
        if (start + HEX_LENGTH > input.length()) {
            return false;
        }
        for (int index = start; index < start + HEX_LENGTH; index++) {
            if (Character.digit(input.charAt(index), 16) < 0) {
                return false;
            }
        }
        return true;
    }
}
