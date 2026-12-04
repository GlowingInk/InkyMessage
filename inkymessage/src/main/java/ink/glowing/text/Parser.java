package ink.glowing.text;

import ink.glowing.text.modifier.Modifier;
import ink.glowing.text.modifier.Modifier.ArgumentValue;
import ink.glowing.text.modifier.Modifier.Arguments;
import ink.glowing.text.modifier.ModifierFinder;
import ink.glowing.text.placeholder.Placeholder;
import ink.glowing.text.replace.Replacer.FoundSpot;
import ink.glowing.text.symbolic.SymbolicStyle;
import ink.glowing.text.utils.function.CharPredicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import static ink.glowing.text.InkyMessage.*;
import static ink.glowing.text.modifier.Modifier.ArgumentValue.argumentValue;
import static ink.glowing.text.modifier.Modifier.Arguments.arguments;
import static ink.glowing.text.modifier.ModifierFinder.composeModifierFinders;
import static net.kyori.adventure.text.Component.empty;
import static net.kyori.adventure.text.Component.text;

/**
 * Internal parser class for converting formatted text strings into styled components.
 * Handles placeholders, style modifiers, color codes, and replacement spots.
 */
@ApiStatus.Internal
final class Parser {
    private static final int NO_END = -1;

    private static final byte[] HEX_DIGITS = new byte[128]; static {
        Arrays.fill(HEX_DIGITS, (byte) -1);
        String chars = "0123456789abcdef";
        for (byte value = 0; value < chars.length(); value++) {
            char ch = chars.charAt(value);
            HEX_DIGITS[ch] = value;
            HEX_DIGITS[Character.toUpperCase(ch)] = value;
        }
    }

    private static final CharPredicate MODIFIER_LABEL_END = CharPredicate.anyOf(":) ");
    private static final CharPredicate MODIFIER_PARAM_END = CharPredicate.anyOf(" )");
    private static final CharPredicate PLACEHOLDER_LABEL_END = CharPredicate.anyOf(":}");
    private static final CharPredicate PLACEHOLDER_END = CharPredicate.of('}');

    private final char[] textArr;
    private final int textLength;
    private final Context context;
    /**
     * Sorted by start ascending, then by end descending, so the longest spot comes first.
     */
    private final FoundSpot[] spots;

    private int cursor;

    private Parser(@NotNull String textStr, @NotNull Context context) {
        this.textArr = textStr.toCharArray();
        this.textLength = textArr.length;
        this.context = context;
        this.spots = context.matchReplacements(textStr).toArray(FoundSpot[]::new);
    }

    static @NotNull Component parse(@NotNull String textStr, @NotNull Context context) {
        if (textStr.isEmpty()) return empty();
        return new Parser(textStr, context).parseRecursive(0, NO_END, NO_END, new LinearState(null), Style.empty());
    }

    private static final class LinearState {
        private final @Nullable LinearState parent;
        private Style lastStyle = Style.empty();

        LinearState(@Nullable LinearState parent) {
            this.parent = parent;
        }

        void apply(@NotNull UnaryOperator<Style> change) {
            for (LinearState state = this; state != null; state = state.parent) {
                state.lastStyle = change.apply(state.lastStyle);
            }
        }
    }

    /**
     * Recursively parses text segments while handling nested syntax structures.
     * Leaves the cursor on the stopping character, or at the end of the text if none was found.
     * @param from starting index for parsing
     * @param endA first unescaped stopping character
     * @param endB second unescaped stopping character
     * @param state current state
     * @param rootStyle style of the resulting root
     * @return component built from the parsed segment
     */
    private @NotNull Component parseRecursive(
            int from,
            int endA,
            int endB,
            @NotNull LinearState state,
            @NotNull Style rootStyle
    ) {
        var builder = text().style(rootStyle);
        int plainStart = from;
        cursor = from;
        while (cursor < textLength) {
            int start = cursor;
            char ch = textArr[start];
            if (isFormatChar(ch) && start + 1 < textLength && isUnescapedAt(textArr, start)) {
                switch (textArr[start + 1]) {
                    case '[' -> {
                        appendSegment(builder, plainStart, start, state);
                        builder.append(parseSegment(start + 2, state));
                        plainStart = cursor;
                        continue;
                    }
                    case '{' -> {
                        cursor = start + 1;
                        var placeholder = parsePlaceholder();
                        if (placeholder != null) {
                            appendSegment(builder, plainStart, start, state);
                            builder.append(placeholderComponent(placeholder, Function.identity()).applyFallbackStyle(state.lastStyle));
                            plainStart = cursor;
                            continue;
                        }
                    }
                    case '(' -> {
                        cursor = start + 1;
                        var modifiers = parseModifiers(context);
                        if (cursor < textLength && textArr[cursor] == '[') {
                            appendSegment(builder, plainStart, start, state);
                            builder.append(modifiers.apply(parseSegment(cursor + 1, state)));
                            plainStart = cursor;
                            continue;
                        }
                        if (cursor < textLength && textArr[cursor] == '{') {
                            var placeholder = parsePlaceholder();
                            if (placeholder != null) {
                                appendSegment(builder, plainStart, start, state);
                                builder.append(placeholderComponent(placeholder, modifiers).applyFallbackStyle(state.lastStyle));
                                plainStart = cursor;
                                continue;
                            }
                        }
                    }
                    default -> { }
                }
            } else if ((ch == endA || ch == endB) && isUnescapedAt(textArr, start)) {
                appendSegment(builder, plainStart, start, state);
                return builder.build();
            }
            cursor = start + 1;
        }
        appendSegment(builder, plainStart, textLength, state);
        return builder.build();
    }

    /**
     * Parses segment content after {@code &[} and the modifiers following its closing bracket.
     * The segment root takes the style it was opened with, so modifiers override it.
     * @param from index of the first char of the segment content
     * @param state state of the enclosing text
     * @return parsed segment with modifiers applied
     */
    private @NotNull Component parseSegment(int from, @NotNull LinearState state) {
        Component content = parseRecursive(from, ']', NO_END, new LinearState(state), state.lastStyle);
        if (cursor >= textLength) return content;
        cursor++;
        return parseModifiers(context).apply(content);
    }

    private @NotNull Component placeholderComponent(
            @NotNull PlaceholderData data,
            @NotNull Function<Component, Component> outerModifiers
    ) {
        var localModifiers = parseModifiers(composeModifierFinders(context, data.placeholder()::findLocalModifier));
        Component retrieved = data.placeholder().retrieve(data.params(), context);
        return outerModifiers.apply(localModifiers.apply(retrieved));
    }

    /**
     * Processes a text segment between specified indices, applying symbolic styles and replacements.
     * @param builder target component builder
     * @param from start index (inclusive)
     * @param until end index (exclusive)
     * @param state current state
     */
    private void appendSegment(@NotNull TextComponent.Builder builder, int from, int until, @NotNull LinearState state) {
        if (from == until) return;
        int lastAppend = from;
        int spotIndex = firstSpotAt(from);
        for (int index = from; index < until; index++) {
            while (spotIndex < spots.length && spots[spotIndex].start() < index) spotIndex++;
            if (spotIndex < spots.length && spots[spotIndex].start() == index) {
                int fitting = fittingSpot(spotIndex, until);
                if (fitting != -1) {
                    var spot = spots[fitting];
                    appendPlain(builder, lastAppend, index, state);
                    builder.append(spot.replacement().apply(spot.count()).applyFallbackStyle(state.lastStyle));
                    lastAppend = spot.end();
                    index = lastAppend - 1;
                    spotIndex = fitting + 1;
                    continue;
                }
            }
            if (!isFormatChar(textArr[index]) || index + 1 == until || isEscapedAt(textArr, index)) continue;
            char styleCh = textArr[index + 1];
            if (styleCh == '#' || styleCh == 'x') {
                boolean quirky = styleCh == 'x';
                int end = index + (quirky ? 14 : 8);
                if (end > until) continue;
                TextColor color = quirky ? parseQuirkyHexColor(index) : parseHexColor(index + 2, 1);
                if (color == null) continue;
                appendPlain(builder, lastAppend, index, state);
                state.apply(style -> style.color(color));
                lastAppend = end;
                index = end - 1;
            } else {
                SymbolicStyle symbolic = context.findSymbolicStyle(styleCh);
                if (symbolic == null) continue;
                appendPlain(builder, lastAppend, index, state);
                state.apply(symbolic::merge);
                lastAppend = index + 2;
                index++;
            }
        }
        appendPlain(builder, lastAppend, until, state);
    }

    private void appendPlain(@NotNull TextComponent.Builder builder, int from, int until, @NotNull LinearState state) {
        if (from >= until) return;
        builder.append(text(unescape(textArr, from, until), state.lastStyle));
    }

    /**
     * Finds the first replacement spot starting at or after the index.
     * @param index text index
     * @return index of the spot, or the spots count if there's none
     */
    private int firstSpotAt(int index) {
        int low = 0;
        int high = spots.length;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (spots[mid].start() < index) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return low;
    }

    /**
     * Finds the longest spot with the same start as the provided one that ends within the limit.
     * @param spotIndex index of the first spot with the start
     * @param until maximum allowed end index for replacement
     * @return index of the matching spot, or {@code -1} if none
     */
    private int fittingSpot(int spotIndex, int until) {
        int start = spots[spotIndex].start();
        for (int i = spotIndex; i < spots.length && spots[i].start() == start; i++) {
            if (spots[i].end() <= until) return i;
        }
        return -1;
    }

    /**
     * Parses a {@code &x&R&R&G&G&B&B} color.
     * @param index index of the first format char
     * @return parsed color, or {@code null} if the code is invalid
     */
    private @Nullable TextColor parseQuirkyHexColor(int index) {
        for (int separator = index + 2; separator < index + 14; separator += 2) {
            if (!isFormatChar(textArr[separator])) return null;
        }
        return parseHexColor(index + 3, 2);
    }

    /**
     * Parses six hex digits into a color.
     * @param from index of the first digit
     * @param step distance between digits
     * @return parsed color, or {@code null} if any digit is invalid
     */
    private @Nullable TextColor parseHexColor(int from, int step) {
        int rgb = 0;
        for (int i = 0; i < 6; i++) {
            char ch = textArr[from + i * step];
            int digit;
            if (ch >>> 7 != 0 || (digit = HEX_DIGITS[ch]) < 0) return null;
            rgb = rgb << 4 | digit;
        }
        return TextColor.color(rgb);
    }

    /**
     * Parses and prepares consecutive {@code (label:param value)} modifiers.
     * Stops before the first one that fails to parse.
     * @param modifierFinder source of style modifiers
     * @return function applying all parsed modifiers
     */
    private @NotNull Function<Component, Component> parseModifiers(@NotNull ModifierFinder modifierFinder) {
        Function<Component, Component> modifiers = Function.identity();
        while (cursor < textLength && textArr[cursor] == '(') {
            int start = cursor;
            Function<Component, Component> modification = parseModifier(modifierFinder);
            if (modification == null) {
                cursor = start;
                break;
            }
            modifiers = modifiers.andThen(modification);
        }
        return modifiers;
    }

    /**
     * Parses and prepares a single modifier starting at its opening parenthesis.
     * @param modifierFinder source of style modifiers
     * @return function applying the modifier, or {@code null} if it fails to parse
     */
    private @Nullable Function<Component, Component> parseModifier(@NotNull ModifierFinder modifierFinder) {
        int labelStart = ++cursor;
        if (!seek(MODIFIER_LABEL_END)) return null;
        Modifier modifier = modifierFinder.findModifier(unescape(textArr, labelStart, cursor));
        if (modifier == null) return null;
        Arguments arguments = parseArguments(modifier);
        if (arguments == null) return null;
        cursor++;
        return modifier.prepareModification(arguments, context);
    }

    /**
     * Parses modifier arguments, starting at the char that ended the label and leaving the cursor on the closing {@code )}.
     * @param modifier modifier to parse the arguments for
     * @return parsed arguments, or {@code null} if they fail to parse
     */
    private @Nullable Arguments parseArguments(@NotNull Modifier modifier) {
        if (textArr[cursor] == ')') return Arguments.empty();
        String param = "";
        if (textArr[cursor] == ':') {
            int paramStart = ++cursor;
            if (!seek(MODIFIER_PARAM_END)) return null;
            param = unescape(textArr, paramStart, cursor);
            if (textArr[cursor] == ')') return arguments(param);
        }
        if (++cursor >= textLength) return null;
        char ch = textArr[cursor];
        if (ch == '[' || ch == '<') {
            return parseArgumentList(param, modifier.unknownArgumentType(param) == ArgumentValue.Type.STRING);
        }
        Component value = parseRecursive(cursor, ')', NO_END, new LinearState(null), Style.empty());
        return cursor < textLength ? arguments(param, List.of(argumentValue(value))) : null;
    }

    /**
     * Parses space-separated {@code [rich]}, {@code <plain>} and bare values until the closing {@code )}.
     * @param param modifier parameter
     * @param unknownAsString whether bare values are plain
     * @return parsed arguments, or {@code null} if the list isn't closed
     */
    private @Nullable Arguments parseArgumentList(@NotNull String param, boolean unknownAsString) {
        List<ArgumentValue> values = new ArrayList<>();
        while (cursor < textLength) {
            switch (textArr[cursor]) {
                case ')' -> {
                    return arguments(param, values);
                }
                case ' ' -> cursor++;
                case '[' -> values.add(argumentValue(parseSegment(cursor + 1, new LinearState(null))));
                case '<' -> {
                    cursor++;
                    String value = parsePlainValue('>', NO_END);
                    if (value == null) return null;
                    cursor++;
                    values.add(argumentValue(value));
                }
                default -> {
                    if (unknownAsString) {
                        String value = parsePlainValue(' ', ')');
                        if (value == null) return null;
                        values.add(argumentValue(value));
                    } else {
                        values.add(argumentValue(parseRecursive(cursor, ' ', ')', new LinearState(null), Style.empty())));
                    }
                }
            }
        }
        return null;
    }

    /**
     * Extracts plain text until an unescaped {@code endA} or {@code endB} character, leaving the cursor on it.
     * Placeholders are inserted as plain text.
     * @param endA first stopping character
     * @param endB second stopping character, or {@link #NO_END}
     * @return extracted text, or {@code null} if no stopping character was found
     */
    private @Nullable String parsePlainValue(int endA, int endB) {
        StringBuilder builder = new StringBuilder();
        int plainStart = cursor;
        while (cursor < textLength) {
            int start = cursor;
            char ch = textArr[start];
            if ((ch == endA || ch == endB) && isUnescapedAt(textArr, start)) {
                return builder.append(unescape(textArr, plainStart, start)).toString();
            }
            if (
                    isFormatChar(ch) && start + 1 < textLength && textArr[start + 1] == '{' &&
                    isUnescapedAt(textArr, start)
            ) {
                cursor = start + 1;
                var placeholder = parsePlaceholder();
                if (placeholder != null) {
                    builder.append(unescape(textArr, plainStart, start))
                            .append(placeholder.placeholder().retrievePlain(placeholder.params(), context));
                    plainStart = cursor;
                    continue;
                }
            }
            cursor = start + 1;
        }
        return null;
    }

    /**
     * Parses {@code {label:params}} starting at the opening brace.
     * @return parsed placeholder, or {@code null} if it fails to parse
     */
    private @Nullable PlaceholderData parsePlaceholder() {
        int labelStart = ++cursor;
        if (!seek(PLACEHOLDER_LABEL_END)) return null;
        Placeholder placeholder = context.findPlaceholder(unescape(textArr, labelStart, cursor));
        if (placeholder == null) return null;
        String params = "";
        if (textArr[cursor] == ':') {
            int paramsStart = ++cursor;
            if (!seek(PLACEHOLDER_END)) return null;
            params = unescape(textArr, paramsStart, cursor);
        }
        cursor++;
        return new PlaceholderData(placeholder, params);
    }

    private record PlaceholderData(@NotNull Placeholder placeholder, @NotNull String params) { }

    /**
     * Advances the cursor until any of the specified unescaped characters is found.
     * @param until set of target characters
     * @return true if any character found, false otherwise
     */
    private boolean seek(@NotNull CharPredicate until) {
        for (; cursor < textLength; cursor++) {
            if (until.test(textArr[cursor]) && isUnescapedAt(textArr, cursor)) return true;
        }
        return false;
    }

    private static boolean isFormatChar(char ch) {
        return ch == '&' || ch == '§';
    }
}
