// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import java.util.LinkedHashMap;
import java.util.Map;

/** No audio, tools, credentials or history are retained. Caller serializes access. */
final class Conversation {
    String turn = "";
    String phase = "hidden", command = "", answer = "";
    double level;
    long levelAt, changedAt, turnStartedAt;

    static String text(Object value, int limit) {
        if (!(value instanceof String)) return "";
        String s = (String) value;
        int count = s.codePointCount(0, s.length());
        return count <= limit ? s : s.substring(0, s.offsetByCodePoints(0, limit));
    }
    static Double level(Object value) {
        if (!(value instanceof Number)) return null;
        double d = ((Number) value).doubleValue();
        return Double.isNaN(d) || Double.isInfinite(d) ? null : Math.max(0, Math.min(1, d));
    }
    void clear(long now) {
        phase = "hidden"; command = ""; answer = ""; level = 0; changedAt = now;
    }
    private void begin(String nextPhase, long now) {
        turnStartedAt=now;
        turn=java.util.UUID.randomUUID().toString().replace("-", "");
        command=""; answer=""; level=0; levelAt=0;
        phase=nextPhase; changedAt=now;
    }
    void event(String name, Map<String, Object> data, long now) {
        if (name.equals("ks.voice.overlay")) {
            String overlay=text(data.get("overlay"),16);
            if ("hidden".equals(overlay)) clear(now);
            else if (phase.equals("hidden") && (overlay.equals("full") || overlay.equals("docked"))) {
                // Previews and announcements can show while voice state is idle.
                // Start empty; never restore the previous conversation's text.
                begin("speaking",now);
            }
        } else if (name.equals("ks.voice.state")) {
            String state = text(data.get("state"), 32);
            if (state.equals("listening")) {
                // A new utterance must not show the previous speaker's answer.
                begin("listening",now);
            } else if (!phase.equals("hidden") && state.equals("processing")) phase = "thinking";
            else if (!phase.equals("hidden") && state.equals("responding")) phase = "speaking";
            // Idle can precede overlay dismissal; preserve the answer until dismissal.
            level = 0; changedAt = now;
        } else if (name.equals("ks.voice.text")) {
            // Late text after dismissal must not reopen the panel.
            if (phase.equals("hidden")) return;
            command = text(data.get("command"), 1200);
            answer = text(data.get("answer"), 6000);
            if (Boolean.TRUE.equals(data.get("announcement"))) phase = "announcement";
            changedAt = now;
        } else if (name.equals("ks.voice.level")) {
            Double next = level(data.get("level"));
            if (next != null) { level = next; levelAt = now; }
        }
    }
    double currentLevel(long now) {
        return !phase.equals("hidden") && !phase.equals("thinking") && now-levelAt < 1000 ? level : 0;
    }
    Map<String, Object> view() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("phase", phase); result.put("speaker", ""); result.put("color", "");
        result.put("command", command); result.put("answer", answer);
        return result;
    }
}
