package com.liftlogic.app.ui.views;

import com.liftlogic.app.core.model.MuscleRegion;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Which muscle a finger means. Some muscles are smaller than a finger, so a touch beside a shape counts too, and
 * the nearest shape wins. The points are in the units of {@link BodyShapes}, on the drawn half of a figure.
 */
final class BodyTouch {
    /** Straight pieces of one curve. More are not seen by a finger. */
    private static final int PIECES = 8;
    /** Asked for in every drawing, and values() makes a new list every time. */
    static final MuscleRegion[] REGIONS = MuscleRegion.values();

    private final Map<MuscleRegion, List<float[]>> front = outlines(BodyShapes.FRONT);
    private final Map<MuscleRegion, List<float[]>> back = outlines(BodyShapes.BACK);

    /**
     * @param x     from the middle line, the same for both halves
     * @param reach how far beside a shape a touch still counts
     * @return null when nothing is near
     */
    MuscleRegion at(boolean isFront, float x, float y, float reach) {
        MuscleRegion nearest = null;
        double best = reach;
        for (Map.Entry<MuscleRegion, List<float[]>> region : (isFront ? front : back).entrySet()) {
            for (float[] outline : region.getValue()) {
                double distance = contains(outline, x, y) ? 0 : distance(outline, x, y);
                if (distance < best || distance == 0) {
                    best = distance;
                    nearest = region.getKey();
                }
            }
        }
        return nearest;
    }

    /** Left, top, right and bottom of the drawn half of a region. */
    float[] bounds(boolean isFront, MuscleRegion region) {
        float[] box = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (float[] outline : (isFront ? front : back).get(region)) {
            for (int i = 0; i < outline.length; i += 2) {
                box[0] = Math.min(box[0], outline[i]);
                box[1] = Math.min(box[1], outline[i + 1]);
                box[2] = Math.max(box[2], outline[i]);
                box[3] = Math.max(box[3], outline[i + 1]);
            }
        }
        return box;
    }

    private static Map<MuscleRegion, List<float[]>> outlines(Map<MuscleRegion, String[]> shapes) {
        Map<MuscleRegion, List<float[]>> result = new EnumMap<>(MuscleRegion.class);
        for (Map.Entry<MuscleRegion, String[]> shape : shapes.entrySet()) {
            List<float[]> outlines = new ArrayList<>();
            for (String path : shape.getValue()) {
                outlines.add(outline(path));
            }
            result.put(shape.getKey(), outlines);
        }
        return result;
    }

    /** The corners of a path made of M, L, C and Z, as x and y in turn. */
    static float[] outline(String path) {
        List<Float> points = new ArrayList<>();
        for (String part : path.split("(?=[MLCZ])")) {
            float[] numbers = numbers(part);
            char step = part.charAt(0);
            for (int i = 0; step == 'C' && i + 5 < numbers.length; i += 6) {
                curve(points, numbers, i);
            }
            for (int i = 0; step != 'C' && i < numbers.length; i++) {
                points.add(numbers[i]);
            }
        }
        float[] result = new float[points.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = points.get(i);
        }
        return result;
    }

    private static float[] numbers(String part) {
        String text = part.substring(1).trim();
        String[] words = text.isEmpty() ? new String[0] : text.split("[ ,]+");
        float[] result = new float[words.length];
        for (int i = 0; i < words.length; i++) {
            result[i] = Float.parseFloat(words[i]);
        }
        return result;
    }

    private static void curve(List<Float> points, float[] to, int at) {
        float fromX = points.get(points.size() - 2);
        float fromY = points.get(points.size() - 1);
        for (int i = 1; i <= PIECES; i++) {
            float t = i / (float) PIECES;
            points.add(onCurve(t, fromX, to[at], to[at + 2], to[at + 4]));
            points.add(onCurve(t, fromY, to[at + 1], to[at + 3], to[at + 5]));
        }
    }

    private static float onCurve(float t, float from, float first, float second, float to) {
        float left = 1 - t;
        return left * left * left * from + 3 * left * left * t * first + 3 * left * t * t * second + t * t * t * to;
    }

    /** Counts the sides that a line to the right crosses: an odd number means inside. */
    private static boolean contains(float[] outline, float x, float y) {
        boolean inside = false;
        for (int i = 0, j = outline.length - 2; i < outline.length; j = i, i += 2) {
            boolean crosses = outline[i + 1] > y != outline[j + 1] > y;
            if (crosses && x < (outline[j] - outline[i]) * (y - outline[i + 1]) / (outline[j + 1] - outline[i + 1])
                    + outline[i]) {
                inside = !inside;
            }
        }
        return inside;
    }

    private static double distance(float[] outline, float x, float y) {
        double best = Double.MAX_VALUE;
        for (int i = 0, j = outline.length - 2; i < outline.length; j = i, i += 2) {
            float sideX = outline[i] - outline[j];
            float sideY = outline[i + 1] - outline[j + 1];
            float length = sideX * sideX + sideY * sideY;
            float along = length == 0 ? 0 : ((x - outline[j]) * sideX + (y - outline[j + 1]) * sideY) / length;
            float near = Math.max(0, Math.min(1, along));
            best = Math.min(best, Math.hypot(x - outline[j] - near * sideX, y - outline[j + 1] - near * sideY));
        }
        return best;
    }
}
