package com.liftlogic.app.ui.views;

import com.liftlogic.app.core.model.MuscleRegion;

import java.util.EnumMap;
import java.util.Map;

/**
 * The shapes of the body for {@link BodyMapView}, drawn for this app. Every shape is one half of a figure: x is
 * measured from the middle line, and the view draws it a second time as a mirror. A figure is from -76 to 76
 * wide and from 0 to 408 high. The gaps between the muscles are the body behind them.
 */
final class BodyShapes {
    static final float HALF_WIDTH = 76;
    static final float HEIGHT = 408;

    /** Head, arm, torso and leg. The same for both figures. */
    static final String[] BODY = {
            "M0,8 C11,8 17,16 17,28 C17,42 9,54 0,54 Z",
            "M0,50 L9,48 L10,61 C15,69 27,72 40,77 L30,84 L0,84 Z",
            "M50,92 C58,100 58,118 58,130 C64,144 69,164 70,186 L73,204 C75,214 71,224 66,223 C61,222 61,212 61,204 L60,188 C52,172 47,150 46,132 Z",
            "M0,76 L36,76 C50,80 52,96 47,112 C45,136 37,150 32,172 C32,186 37,198 40,214 L0,232 Z",
            "M40,206 C46,236 44,268 34,302 C33,312 34,318 34,326 C34,346 26,364 22,380 L24,392 C26,398 18,400 13,398 L10,392 L11,378 C6,356 5,338 8,320 C9,310 8,302 6,290 C2,268 1,250 1,226 Z"};

    /** Front of the shin: only a drawing, the app counts no sets for it. */
    static final String[] SHIN = {
            "M12,318 C16,322 20,330 20,344 C20,356 18,366 16,374 C11,356 9,338 12,318 Z",
            "M24,316 C30,322 31,334 29,346 C27,356 24,364 21,370 C23,352 24,334 24,316 Z"};

    static final Map<MuscleRegion, String[]> FRONT = new EnumMap<>(MuscleRegion.class);
    static final Map<MuscleRegion, String[]> BACK = new EnumMap<>(MuscleRegion.class);

    static {
        front(FRONT);
        back(BACK);
    }

    private BodyShapes() {
    }

    private static void front(Map<MuscleRegion, String[]> shapes) {
        shapes.put(MuscleRegion.FRONT_DELTS, new String[]{
                "M33,79 C41,79 47,84 48,93 C48,101 46,107 43,111 C39,104 35,95 31,88 Z"});
        shapes.put(MuscleRegion.SIDE_DELTS, new String[]{
                "M46,83 C55,86 58,96 57,110 C56,115 54,117 52,118 C50,115 48,113 46,111 C50,102 51,92 46,83 Z"});
        shapes.put(MuscleRegion.CHEST, new String[]{
                "M2,84 C10,81 21,82 28,89 C33,96 38,104 40,111 C35,120 24,125 14,124 C8,124 4,121 2,118 Z"});
        shapes.put(MuscleRegion.BICEPS, new String[]{
                "M44,115 C49,113 53,118 55,126 C57,136 57,144 55,150 C51,149 48,146 46,140 C44,131 43,122 44,115 Z"});
        shapes.put(MuscleRegion.FOREARMS, new String[]{
                "M47,147 C51,152 55,154 58,150 C63,160 67,174 68,188 C67,193 64,194 62,191 C55,177 49,163 47,147 Z"});
        shapes.put(MuscleRegion.ABS, new String[]{
                "M2,124 C6,127 11,128 15,127 L16,141 L2,141 Z",
                "M2,144 L16,144 L17,159 L2,159 Z",
                "M2,162 L17,162 L17,178 L2,178 Z",
                "M2,181 L17,181 C17,196 11,211 2,220 Z"});
        shapes.put(MuscleRegion.OBLIQUES, new String[]{
                "M19,127 C28,126 35,121 40,115 C40,132 34,150 29,170 C28,184 31,192 34,200 C29,204 24,207 19,208 C21,196 20,186 20,174 Z"});
        shapes.put(MuscleRegion.ADDUCTORS, new String[]{
                "M4,228 C10,224 14,222 18,220 C19,236 16,254 10,270 C6,257 4,243 4,228 Z"});
        shapes.put(MuscleRegion.QUADS, new String[]{
                "M21,218 C27,212 32,210 37,210 C43,236 41,264 32,292 C30,298 27,300 24,299 C21,290 19,281 17,268 C21,252 23,236 21,218 Z",
                "M15,272 C17,282 20,291 21,299 C18,304 12,303 10,298 C8,290 10,281 15,272 Z"});
    }

    private static void back(Map<MuscleRegion, String[]> shapes) {
        shapes.put(MuscleRegion.UPPER_BACK, new String[]{
                "M2,58 L8,57 C10,66 18,72 30,76 C27,84 25,92 24,100 C18,112 10,122 2,132 Z"});
        shapes.put(MuscleRegion.REAR_DELTS, new String[]{
                "M33,78 C41,78 47,83 48,92 C48,99 46,104 43,107 C37,104 31,99 27,94 C28,88 30,83 33,78 Z"});
        shapes.put(MuscleRegion.SIDE_DELTS, new String[]{
                "M46,83 C55,86 58,96 57,110 C56,114 54,116 52,117 C50,113 48,111 45,109 C50,101 51,92 46,83 Z"});
        shapes.put(MuscleRegion.LATS, new String[]{
                "M26,98 C31,103 37,107 43,110 C43,130 37,148 30,166 C24,170 16,166 11,158 C7,150 5,142 4,135 C13,124 21,112 26,98 Z"});
        shapes.put(MuscleRegion.LOWER_BACK, new String[]{
                "M2,140 C5,152 10,163 17,169 C22,173 26,173 29,172 C29,180 30,186 32,191 C22,190 11,194 2,202 Z"});
        shapes.put(MuscleRegion.TRICEPS, new String[]{
                "M44,112 C49,112 53,117 55,124 C57,134 57,143 55,150 C52,152 49,150 47,146 C44,136 43,123 44,112 Z"});
        shapes.put(MuscleRegion.FOREARMS, new String[]{
                "M47,152 C51,156 55,156 58,152 C63,162 67,175 68,188 C67,193 64,194 62,191 C55,179 49,166 47,152 Z"});
        shapes.put(MuscleRegion.GLUTES, new String[]{
                "M2,207 C11,196 23,193 33,195 C39,204 41,215 38,226 C31,235 16,238 6,234 C3,226 2,217 2,207 Z"});
        shapes.put(MuscleRegion.HAMSTRINGS, new String[]{
                "M5,239 C10,241 16,241 20,240 C21,256 20,276 16,294 C14,300 11,301 9,298 C6,280 4,259 5,239 Z",
                "M23,239 C30,237 36,233 40,229 C43,252 39,274 32,296 C29,302 25,301 22,297 C23,279 24,259 23,239 Z"});
        shapes.put(MuscleRegion.CALVES, new String[]{
                "M9,312 C13,307 17,308 19,312 C20,326 20,340 18,352 C15,356 12,355 11,351 C7,338 6,325 9,312 Z",
                "M22,312 C25,307 30,308 32,314 C34,327 31,341 27,352 C25,356 22,355 21,351 C21,338 22,325 22,312 Z"});
    }
}
