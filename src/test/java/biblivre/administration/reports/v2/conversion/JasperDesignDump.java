package biblivre.administration.reports.v2.conversion;

import java.awt.Color;
import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.sf.jasperreports.crosstabs.JRCrosstabGroup;
import net.sf.jasperreports.engine.JRConditionalStyle;
import net.sf.jasperreports.engine.JRExpression;
import net.sf.jasperreports.engine.JRGroup;
import net.sf.jasperreports.engine.JRLine;
import net.sf.jasperreports.engine.JRLineBox;
import net.sf.jasperreports.engine.JRParagraph;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JRPen;
import net.sf.jasperreports.engine.JRPropertiesHolder;
import net.sf.jasperreports.engine.JRStyle;
import net.sf.jasperreports.engine.JRVariable;
import net.sf.jasperreports.engine.design.JasperDesign;
import net.sf.jasperreports.engine.xml.JRXmlLoader;

/**
 * Prints a loaded {@link JasperDesign} as sorted {@code path = value} lines, walking its public
 * getters by reflection, in a form that does not depend on the JasperReports version.
 *
 * <p>It is the oracle for {@link Jasper6JrxmlConverter}: the expected {@code .jasper6.dump} files
 * next to the JasperReports 6 test templates were printed by this class running on JasperReports
 * 6.21.5, from the original templates. The test prints the converted templates on JasperReports 7
 * and compares. To regenerate them, compile this file against JasperReports 6.21.5 and run {@link
 * #main} with each template and its {@code .jasper6.dump} path.
 *
 * <p>The normalizations below cover API differences between the versions only (getter names, values
 * Jasper 7 stopped exposing, links it makes when filling instead of loading); none of them hides a
 * property of the template.
 */
public final class JasperDesignDump {

    private static final Set<String> SKIPPED_GETTERS =
            new HashSet<>(
                    Arrays.asList(
                            // Object identity, back references and engine internals.
                            "getClass",
                            "getUUID",
                            "getEventSupport",
                            "getOrigin",
                            "getDefaultStyleProvider",
                            "getElementGroup",
                            "getStyleContainer",
                            "getChunks",
                            "getJasperReportsContext",
                            "getCompileData",
                            "getId",
                            "getParent",
                            "getHashCode",
                            "getParentProperties",
                            "getPropertiesMap",
                            "getParentStyle",
                            "getConditionalStyleParent",
                            "getParagraphContainer",
                            "getBoxContainer",
                            "getPenContainer",
                            // Values derived from others, or loading classes.
                            "getValueClass",
                            "getNestedType",
                            "getDefaultLineColor",
                            "getDefaultLineWidth",
                            "getFont",
                            "isStretchWithOverflow",
                            "getDetailSection",
                            "getElements",
                            "getAllElements",
                            "getDefaultStyle",
                            "getTitleCell",
                            // Only in one version: Band is the only section type in 7; dpi is new.
                            "getSectionType",
                            "getSectionTypeValue",
                            "getDpi",
                            // Duplicates of the array getters.
                            "getMainDesignDataset",
                            "getMainDataset",
                            "getCrosstabParameters",
                            "getStylesList",
                            "getStylesMap",
                            "getGroupsList",
                            "getGroupsMap",
                            "getParametersList",
                            "getParametersMap",
                            "getFieldsList",
                            "getFieldsMap",
                            "getVariablesList",
                            "getVariablesMap",
                            "getSortFieldsList",
                            "getSortFieldsMap",
                            "getDatasetsList",
                            "getDatasetMap",
                            "getImportsSet",
                            "getTemplatesList",
                            "getScriptletsList",
                            "getScriptletsMap",
                            "getPropertyExpressionsList",
                            "getHyperlinkParametersList",
                            "getConditionalStylesList",
                            "getCellsList",
                            "getRowGroupsList",
                            "getColumnGroupsList",
                            "getMeasuresList",
                            "getRowGroupIndicesMap",
                            "getColumnGroupIndicesMap",
                            "getMeasureIndicesMap",
                            "getParametersMapList",
                            "getCellsMap",
                            "getExpressionsList",
                            "getLinkParameters",
                            "getDatasetParameters"));

    /** Element references that one version holds as objects and the other as names. */
    private static final Set<String> NAMED_REFERENCES =
            Set.of("ResetGroup", "IncrementGroup", "EvaluationGroup", "PrintWhenGroupChanges");

    private JasperDesignDump() {}

    /** Usage: {@code JasperDesignDump template.jrxml output.dump}. */
    public static void main(String[] args) throws Exception {
        Files.writeString(
                Path.of(args[1]), dump(JRXmlLoader.load(args[0])), StandardCharsets.UTF_8);
    }

    public static String dump(JasperDesign design) throws Exception {
        StringBuilder out = new StringBuilder();
        walk("report", design, out, Collections.newSetFromMap(new IdentityHashMap<>()), 0);

        LinkedHashSet<String> lines =
                new LinkedHashSet<>(Arrays.asList(out.toString().split("\n")));
        return String.join("\n", lines) + "\n";
    }

    private static String scalar(Object value) {
        if (value instanceof String string) {
            return "\"" + string + "\"";
        }

        if (value instanceof Float || value instanceof Double) {
            double number = ((Number) value).doubleValue();
            return number == Math.rint(number)
                    ? String.valueOf((long) number)
                    : String.valueOf(number);
        }

        if (value instanceof Number || value instanceof Boolean || value instanceof Character) {
            return value.toString();
        }

        if (value instanceof Color color) {
            return String.format("#%06X", color.getRGB() & 0xFFFFFF);
        }

        if (value instanceof Enum<?> constant) {
            try {
                return String.valueOf(constant.getClass().getMethod("getName").invoke(constant));
            } catch (ReflectiveOperationException e) {
                return constant.name();
            }
        }

        if (value instanceof Class<?> type) {
            return type.getName();
        }

        return null;
    }

    private static void walk(
            String path, Object value, StringBuilder out, Set<Object> seen, int depth)
            throws Exception {
        if (value == null || depth > 40) {
            return;
        }

        String scalar = scalar(value);

        if (scalar != null) {
            out.append(path).append(" = ").append(scalar).append('\n');
            return;
        }

        if (value.getClass().isArray()) {
            for (int i = 0; i < Array.getLength(value); i++) {
                walk(path + "[" + i + "]", Array.get(value, i), out, seen, depth + 1);
            }

            return;
        }

        if (value instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) {
                walk(path + "[" + i + "]", list.get(i), out, seen, depth + 1);
            }

            return;
        }

        if (value instanceof Collection<?> collection) {
            List<String> items = new ArrayList<>();

            for (Object item : collection) {
                items.add(String.valueOf(scalar(item)));
            }

            Collections.sort(items);
            out.append(path).append(" = ").append(items).append('\n');
            return;
        }

        if (value instanceof Map<?, ?>
                || !value.getClass().getName().startsWith("net.sf.jasperreports")) {
            return;
        }

        if (value.getClass().getName().endsWith("JRPropertiesMap")) {
            Method names = value.getClass().getMethod("getPropertyNames");
            Method get = value.getClass().getMethod("getProperty", String.class);

            for (String name : (String[]) names.invoke(value)) {
                out.append(path)
                        .append(".property[")
                        .append(name)
                        .append("] = ")
                        .append(get.invoke(value, name))
                        .append('\n');
            }

            return;
        }

        if (value instanceof JRExpression expression) {
            out.append(path).append(" = expr<").append(expression.getText()).append(">\n");
            return;
        }

        if (!seen.add(value)) {
            out.append(path).append(" = @").append(name(value)).append('\n');
            return;
        }

        if (value instanceof JRPropertiesHolder holder && holder.hasProperties()) {
            walk(path, holder.getPropertiesMap(), out, seen, depth + 1);
        }

        for (Method getter : getters(value)) {
            Object property;

            try {
                property = getter.invoke(value);
            } catch (ReflectiveOperationException | RuntimeException e) {
                continue;
            }

            String key = getter.getName().replaceFirst("^(get|is)(Own)?", "");

            // Jasper 6 names enum getters getXValue(); Jasper 7 getX().
            if (key.endsWith("Value") && property instanceof Enum<?>) {
                key = key.substring(0, key.length() - 5);
            }

            if (property instanceof Byte
                    || property instanceof JRVariable variable && variable.isSystemDefined()
                    || value instanceof JRVariable owner && owner.isSystemDefined()
                    || property instanceof JRParameter parameter && parameter.isSystemDefined()
                    // New in Jasper 7.
                    || key.equals("KeepTogether") && value instanceof JRCrosstabGroup
                    // Lines are never filled; Jasper 7 no longer exposes their fill.
                    || key.equals("Fill") && value instanceof JRLine
                    // Jasper 7 links a conditional style to its style when filling.
                    || key.equals("Style") && value instanceof JRConditionalStyle) {
                continue;
            }

            if (key.equals("Fontsize")) {
                key = "FontSize";
            }

            String prefix = path + "." + key;

            if (key.equals("StyleNameReference")
                    || key.equals("StyleName")
                    || key.equals("Style")) {
                if (property != null) {
                    out.append(path)
                            .append(".Style = @")
                            .append(referenceName(property))
                            .append('\n');
                }

                continue;
            }

            if (NAMED_REFERENCES.contains(key) && property != null) {
                out.append(prefix).append(" = @").append(referenceName(property)).append('\n');
                continue;
            }

            if (key.equals("StretchType") && property instanceof Enum<?>) {
                // Renamed in Jasper 6.4; Jasper 6 still reports the old names.
                String stretchType =
                        switch (scalar(property)) {
                            case "RelativeToTallestObject" -> "ElementGroupHeight";
                            case "RelativeToBandHeight" -> "ContainerHeight";
                            default -> scalar(property);
                        };
                out.append(prefix).append(" = ").append(stretchType).append('\n');
                continue;
            }

            if (property instanceof JRStyle style && !key.equals("Styles")) {
                out.append(prefix).append(" = @").append(style.getName()).append('\n');
                continue;
            }

            if (property instanceof JRGroup group && !key.equals("Groups")) {
                out.append(prefix).append(" = @").append(group.getName()).append('\n');
                continue;
            }

            if (key.equals("Expressions") && property instanceof List<?> expressions) {
                // Collected expressions, in an order that differs between versions.
                List<String> texts = new ArrayList<>();

                for (Object expression : expressions) {
                    texts.add(((JRExpression) expression).getText());
                }

                Collections.sort(texts);

                for (String text : texts) {
                    out.append(path).append(".Expressions[] = expr<").append(text).append(">\n");
                }

                continue;
            }

            walk(prefix, property, out, seen, depth + 1);
        }
    }

    private static List<Method> getters(Object value) {
        List<Method> getters = new ArrayList<>();
        Set<String> names = new HashSet<>();

        for (Method method : value.getClass().getMethods()) {
            String name = method.getName();

            if (method.getParameterCount() == 0
                    && !Modifier.isStatic(method.getModifiers())
                    && method.getReturnType() != void.class
                    && (name.startsWith("get") || name.startsWith("is"))
                    && !SKIPPED_GETTERS.contains(name)) {
                getters.add(method);
                names.add(name);
            }
        }

        // A property's own value, not the one resolved through styles.
        getters.removeIf(
                method ->
                        method.getName().startsWith("get")
                                && names.contains("getOwn" + method.getName().substring(3)));
        getters.removeIf(
                method ->
                        method.getName().startsWith("is")
                                && (names.contains("isOwn" + method.getName().substring(2))
                                        || names.contains(
                                                "getOwn" + method.getName().substring(2))));

        // Boxes, paragraphs and pens report their container's style; the container already does.
        if (value instanceof JRLineBox || value instanceof JRParagraph || value instanceof JRPen) {
            getters.removeIf(method -> method.getName().startsWith("getStyle"));
        }

        getters.sort(
                Comparator.comparing(
                        method -> method.getName().replaceFirst("^(get|is)(Own)?", "")));
        return getters;
    }

    private static String referenceName(Object value) {
        return value instanceof String string ? string : name(value);
    }

    private static String name(Object value) {
        try {
            return String.valueOf(value.getClass().getMethod("getName").invoke(value));
        } catch (ReflectiveOperationException e) {
            return value.getClass().getSimpleName();
        }
    }
}
