package nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.HashMap;
import java.util.Map;

/**
 * Text fallback for emoji that the Gear S3 emoji font (BreezeColorEmoji.ttf, Tizen 4.0) has no
 * glyph for. The watch notification protocol only carries plain UTF-8 text plus separate image
 * attributes, so unknown emoji cannot be rendered inline as images; replace them with a similar
 * supported emoji or a readable short label instead. Supported emoji are left untouched.
 */
public final class GearS3EmojiFallback {
    private static final Map<Integer, String> FALLBACKS = new HashMap<>();

    static {
        add(FALLBACKS, 0x1F6D6, "🏠");
        add(FALLBACKS, 0x1F6D7, "[Fahrstuhl]");
        add(FALLBACKS, 0x1F6D8, "[Erdrutsch]");
        add(FALLBACKS, 0x1F6D9, "[Leuchtturm]");
        add(FALLBACKS, 0x1F6DC, "📶");
        add(FALLBACKS, 0x1F6DD, "[Rutsche]");
        add(FALLBACKS, 0x1F6DE, "⚙️");
        add(FALLBACKS, 0x1F6DF, "🆘");
        add(FALLBACKS, 0x1F6FB, "🚚");
        add(FALLBACKS, 0x1F6FC, "⛸️");
        add(FALLBACKS, 0x1F7F0, "=");
        add(FALLBACKS, 0x1F90C, "👌");
        add(FALLBACKS, 0x1F972, "😢");
        add(FALLBACKS, 0x1F977, "[Ninja]");
        add(FALLBACKS, 0x1F978, "🤓");
        add(FALLBACKS, 0x1F979, "🥺");
        add(FALLBACKS, 0x1F9A3, "🐘");
        add(FALLBACKS, 0x1F9A4, "🐦");
        add(FALLBACKS, 0x1F9AB, "🐿️");
        add(FALLBACKS, 0x1F9AC, "🐂");
        add(FALLBACKS, 0x1F9AD, "[Seehund]");
        add(FALLBACKS, 0x1F9CB, "🥤");
        add(FALLBACKS, 0x1F9CC, "👹");
        add(FALLBACKS, 0x1FA74, "👟");
        add(FALLBACKS, 0x1FA75, "💙");
        add(FALLBACKS, 0x1FA76, "🖤");
        add(FALLBACKS, 0x1FA77, "💗");
        add(FALLBACKS, 0x1FA7B, "[Röntgenbild]");
        add(FALLBACKS, 0x1FA7C, "[Krücke]");
        add(FALLBACKS, 0x1FA83, "[Bumerang]");
        add(FALLBACKS, 0x1FA84, "✨");
        add(FALLBACKS, 0x1FA85, "🎉");
        add(FALLBACKS, 0x1FA86, "[Matroschka]");
        add(FALLBACKS, 0x1FA87, "[Maracas]");
        add(FALLBACKS, 0x1FA88, "[Flöte]");
        add(FALLBACKS, 0x1FA89, "[Harfe]");
        add(FALLBACKS, 0x1FA8A, "🎺");
        add(FALLBACKS, 0x1FA8B, "☄️");
        add(FALLBACKS, 0x1FA8C, "✏️");
        add(FALLBACKS, 0x1FA8D, "[Kescher]");
        add(FALLBACKS, 0x1FA8E, "[Schatztruhe]");
        add(FALLBACKS, 0x1FA8F, "[Schaufel]");
        add(FALLBACKS, 0x1FA96, "[Militärhelm]");
        add(FALLBACKS, 0x1FA97, "[Akkordeon]");
        add(FALLBACKS, 0x1FA98, "🥁");
        add(FALLBACKS, 0x1FA99, "💰");
        add(FALLBACKS, 0x1FA9A, "[Handsäge]");
        add(FALLBACKS, 0x1FA9B, "🔧");
        add(FALLBACKS, 0x1FA9C, "[Leiter]");
        add(FALLBACKS, 0x1FA9D, "[Haken]");
        add(FALLBACKS, 0x1FA9E, "[Spiegel]");
        add(FALLBACKS, 0x1FA9F, "[Fenster]");
        add(FALLBACKS, 0x1FAA0, "[Saugglocke]");
        add(FALLBACKS, 0x1FAA1, "🧵");
        add(FALLBACKS, 0x1FAA2, "[Knoten]");
        add(FALLBACKS, 0x1FAA3, "[Eimer]");
        add(FALLBACKS, 0x1FAA4, "[Mausefalle]");
        add(FALLBACKS, 0x1FAA5, "🦷");
        add(FALLBACKS, 0x1FAA6, "[Grabstein]");
        add(FALLBACKS, 0x1FAA7, "[Schild]");
        add(FALLBACKS, 0x1FAA8, "[Felsen]");
        add(FALLBACKS, 0x1FAA9, "[Discokugel]");
        add(FALLBACKS, 0x1FAAA, "[Ausweis]");
        add(FALLBACKS, 0x1FAAB, "🔋");
        add(FALLBACKS, 0x1FAAC, "[Hamsa]");
        add(FALLBACKS, 0x1FAAD, "[Fächer]");
        add(FALLBACKS, 0x1FAAE, "[Kamm]");
        add(FALLBACKS, 0x1FAAF, "[Khanda]");
        add(FALLBACKS, 0x1FAB0, "🦟");
        add(FALLBACKS, 0x1FAB1, "🐛");
        add(FALLBACKS, 0x1FAB2, "🐞");
        add(FALLBACKS, 0x1FAB3, "🐜");
        add(FALLBACKS, 0x1FAB4, "🌿");
        add(FALLBACKS, 0x1FAB5, "[Holz]");
        add(FALLBACKS, 0x1FAB6, "[Feder]");
        add(FALLBACKS, 0x1FAB7, "🌸");
        add(FALLBACKS, 0x1FAB8, "[Koralle]");
        add(FALLBACKS, 0x1FAB9, "[Nest]");
        add(FALLBACKS, 0x1FABA, "🥚");
        add(FALLBACKS, 0x1FABB, "💐");
        add(FALLBACKS, 0x1FABC, "[Qualle]");
        add(FALLBACKS, 0x1FABD, "🕊️");
        add(FALLBACKS, 0x1FABE, "[Kahler Baum]");
        add(FALLBACKS, 0x1FABF, "🦆");
        add(FALLBACKS, 0x1FAC0, "❤️");
        add(FALLBACKS, 0x1FAC1, "💨");
        add(FALLBACKS, 0x1FAC2, "🤗");
        add(FALLBACKS, 0x1FAC3, "🤰");
        add(FALLBACKS, 0x1FAC4, "🤰");
        add(FALLBACKS, 0x1FAC5, "🤴");
        add(FALLBACKS, 0x1FAC6, "[Fingerabdruck]");
        add(FALLBACKS, 0x1FAC8, "🐻");
        add(FALLBACKS, 0x1FACC, "🦋");
        add(FALLBACKS, 0x1FACD, "🐋");
        add(FALLBACKS, 0x1FACE, "🦌");
        add(FALLBACKS, 0x1FACF, "🐴");
        add(FALLBACKS, 0x1FAD0, "🍇");
        add(FALLBACKS, 0x1FAD1, "🌶️");
        add(FALLBACKS, 0x1FAD2, "[Olive]");
        add(FALLBACKS, 0x1FAD3, "🍞");
        add(FALLBACKS, 0x1FAD4, "[Tamale]");
        add(FALLBACKS, 0x1FAD5, "🧀");
        add(FALLBACKS, 0x1FAD6, "🍵");
        add(FALLBACKS, 0x1FAD7, "💧");
        add(FALLBACKS, 0x1FAD8, "[Bohnen]");
        add(FALLBACKS, 0x1FAD9, "[Glas]");
        add(FALLBACKS, 0x1FADA, "[Ingwer]");
        add(FALLBACKS, 0x1FADB, "[Erbsenschote]");
        add(FALLBACKS, 0x1FADC, "🥕");
        add(FALLBACKS, 0x1FADD, "🥒");
        add(FALLBACKS, 0x1FADF, "💦");
        add(FALLBACKS, 0x1FAE0, "😅");
        add(FALLBACKS, 0x1FAE1, "👍");
        add(FALLBACKS, 0x1FAE2, "😮");
        add(FALLBACKS, 0x1FAE3, "🙈");
        add(FALLBACKS, 0x1FAE4, "😕");
        add(FALLBACKS, 0x1FAE5, "😶");
        add(FALLBACKS, 0x1FAE6, "😬");
        add(FALLBACKS, 0x1FAE7, "[Blasen]");
        add(FALLBACKS, 0x1FAE8, "😱");
        add(FALLBACKS, 0x1FAE9, "😴");
        add(FALLBACKS, 0x1FAEA, "😵");
        add(FALLBACKS, 0x1FAEB, "😖");
        add(FALLBACKS, 0x1FAEF, "💥");
        add(FALLBACKS, 0x1FAF0, "🤞");
        add(FALLBACKS, 0x1FAF1, "👉");
        add(FALLBACKS, 0x1FAF2, "👈");
        add(FALLBACKS, 0x1FAF3, "👇");
        add(FALLBACKS, 0x1FAF4, "👆");
        add(FALLBACKS, 0x1FAF5, "👉");
        add(FALLBACKS, 0x1FAF6, "🤗");
        add(FALLBACKS, 0x1FAF7, "👈");
        add(FALLBACKS, 0x1FAF8, "👉");
        add(FALLBACKS, 0x1FAF9, "👍");
        add(FALLBACKS, 0x1FAFA, "👎");
    }

    private GearS3EmojiFallback() {
    }

    private static void add(final Map<Integer, String> map, final int codePoint, final String replacement) {
        map.put(codePoint, replacement);
    }

    /** Replaces emoji missing from the watch font and drops their variation/skin-tone suffix. */
    public static String apply(final String text) {
        if (text == null || text.isEmpty()) return text;
        StringBuilder out = null;
        int i = 0;
        while (i < text.length()) {
            final int cp = text.codePointAt(i);
            final String fallback = FALLBACKS.get(cp);
            if (fallback == null) {
                if (out != null) out.appendCodePoint(cp);
                i += Character.charCount(cp);
                continue;
            }
            if (out == null) {
                out = new StringBuilder(text.length() + 8);
                out.append(text, 0, i);
            }
            out.append(fallback);
            i += Character.charCount(cp);
            while (i < text.length()) {
                final int next = text.codePointAt(i);
                if (next == 0xFE0F || (next >= 0x1F3FB && next <= 0x1F3FF)) {
                    i += Character.charCount(next);
                } else {
                    break;
                }
            }
        }
        return out == null ? text : out.toString();
    }

    /** Applies {@link #apply(String)} to every string value in a JSON object/array. */
    public static String sanitizeJson(final String json) {
        if (json == null || json.isEmpty()) return json;
        try {
            final Object parsed = new JSONTokener(json).nextValue();
            if (parsed instanceof JSONObject) {
                sanitizeJsonObject((JSONObject) parsed);
                return ((JSONObject) parsed).toString();
            }
            if (parsed instanceof JSONArray) {
                sanitizeJsonArray((JSONArray) parsed);
                return ((JSONArray) parsed).toString();
            }
        } catch (final JSONException | RuntimeException ignored) {
            // Keep malformed JSON unchanged; the caller still has the original value.
        }
        return json;
    }

    private static void sanitizeJsonObject(final JSONObject object) throws JSONException {
        final JSONArray names = object.names();
        if (names == null) return;
        for (int i = 0; i < names.length(); i++) {
            final String name = names.optString(i);
            final Object value = object.opt(name);
            if (value instanceof String) {
                final String sanitized = apply((String) value);
                if (!sanitized.equals(value)) object.put(name, sanitized);
            } else if (value instanceof JSONObject) {
                sanitizeJsonObject((JSONObject) value);
            } else if (value instanceof JSONArray) {
                sanitizeJsonArray((JSONArray) value);
            }
        }
    }

    private static void sanitizeJsonArray(final JSONArray array) throws JSONException {
        for (int i = 0; i < array.length(); i++) {
            final Object value = array.opt(i);
            if (value instanceof String) {
                final String sanitized = apply((String) value);
                if (!sanitized.equals(value)) array.put(i, sanitized);
            } else if (value instanceof JSONObject) {
                sanitizeJsonObject((JSONObject) value);
            } else if (value instanceof JSONArray) {
                sanitizeJsonArray((JSONArray) value);
            }
        }
    }
}
