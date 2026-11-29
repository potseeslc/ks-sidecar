// SPDX-License-Identifier: Apache-2.0
package us.colterw.kiosk.companion;

import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;
import java.util.*;
import java.util.concurrent.*;

/** Headless SDK bridge. The ESP32, not this plugin, renders the interface. */
public final class Esp32CompanionPlugin implements KioskPlugin {
    private PluginHost host;
    private ScheduledExecutorService worker;
    private final Conversation conversation = new Conversation();
    private String viewService = "", levelService = "";
    private boolean dryRun = true, levels = true, running, inFlight;
    private long epoch, lastView, lastLevel, retryAfter, previewUntil;
    private Map<String, Object> sentView;
    private double sentLevel = -1;
    private static final Map<String, Object> EMPTY = Collections.emptyMap();
    private static long now() { return System.nanoTime()/1000000; }

    @Override public synchronized void start(PluginHost h, Map<String, Object> settings) {
        host = h; running = true; configure(settings);
        for (String e : Arrays.asList("voice.state", "voice.overlay", "voice.text", "voice.level")) host.subscribe(e);
        // Start hidden; don't replay a conversation that began before the plugin started.
        worker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "esp32-companion"); t.setDaemon(true); return t;
        });
        worker.scheduleWithFixedDelay(this::tick, 0, 125, TimeUnit.MILLISECONDS);
    }
    static String service(Object value, String suffix) {
        String s = Conversation.text(value, 255);
        return s.matches("[a-z][a-z0-9_]*" + suffix) ? s : "";
    }
    @Override public synchronized void configure(Map<String, Object> settings) {
        // Destination changes never replay the previous room's conversation.
        epoch++; inFlight = false; sentView = null; sentLevel = -1;
        viewService = service(settings.get("viewService"), "_companion_view");
        levelService = service(settings.get("levelService"), "_companion_level");
        dryRun = !Boolean.FALSE.equals(settings.get("dryRun"));
        levels = !Boolean.FALSE.equals(settings.get("levels"));
        conversation.clear(now()); previewUntil = 0; retryAfter = 0;
        host.status(dryRun ? "Dry run: no screen writes" : viewService.isEmpty()
            ? "Set the panel's ESPHome view action" : "Waiting for a voice turn", false);
    }
    @Override public synchronized void onEvent(String event, Map<String, Object> payload) {
        if (!running) return;
        if (previewUntil != 0) {
            Object state = payload.get("state");
            boolean newTurn = event.equals("ks.voice.state") &&
                ("listening".equals(state) || "processing".equals(state) || "responding".equals(state));
            if (!newTurn) return; // Background level/idle events must not cancel the preview timer.
            previewUntil = 0;
        }
        conversation.event(event, payload, now());
    }
    @Override public synchronized void execute(String command, Map<String, Object> arguments) {
        if ("clear".equals(command)) { conversation.clear(now()); previewUntil = 0; sentView = null; }
        else if ("preview".equals(command)) {
            conversation.phase = "speaking";
            conversation.command = "What is the weather?";
            conversation.answer = "Display preview only. Your normal controls and album art return when this closes.";
            conversation.changedAt = now(); previewUntil = now()+10000;
        }
    }
    private synchronized void tick() {
        if (!running) return;
        try {
            long t = now();
            if ((previewUntil != 0 && t >= previewUntil) ||
                (!conversation.phase.equals("hidden") && t-conversation.changedAt > 120000)) {
                conversation.clear(t); previewUntil = 0;
            }
            if (dryRun || viewService.isEmpty() || inFlight || t < retryAfter) return;
            Map<String, Object> view = conversation.view();
            if (!view.equals(sentView) || (!conversation.phase.equals("hidden") && t-lastView >= 20000)) {
                send(viewService, view, true, t); return;
            }
            if (levels && !levelService.isEmpty() && !conversation.phase.equals("hidden")) {
                double level = conversation.currentLevel(t);
                if (level != sentLevel || t-lastLevel >= 500) {
                    Map<String, Object> data = new HashMap<>(); data.put("level", level);
                    send(levelService, data, false, t);
                }
            }
        } catch (RuntimeException error) {
            // Never include transcript, raw HA error, credentials or URLs in logs.
            inFlight = false; retryAfter = now()+2000;
            try { host.status("Panel delivery unavailable; will retry", true); } catch (RuntimeException ignored) { }
        }
    }
    private void send(String service, Map<String, Object> data, boolean view, long t) {
        Map<String, Object> message = new HashMap<>();
        message.put("type", "call_service"); message.put("domain", "esphome");
        message.put("service", service); message.put("service_data", data);
        inFlight = true; final long generation = epoch;
        host.haCall(message, (ok, result, error) -> {
            synchronized (Esp32CompanionPlugin.this) {
                if (!running || generation != epoch) return;
                inFlight = false;
                if (ok) {
                    if (view) { sentView = data; lastView = t; }
                    else { sentLevel = ((Number)data.get("level")).doubleValue(); lastLevel = t; }
                    host.status("Connected to panel actions", false);
                } else {
                    retryAfter = now()+2000;
                    host.status("Panel action failed; check HA connection and action names", true);
                }
            }
        });
    }
    @Override public synchronized void stop() {
        running = false; epoch++;
        if (worker != null) { worker.shutdownNow(); worker = null; }
        conversation.clear(now()); sentView = null;
        // Host access is already revoked. Panel watchdog is the final cleanup path.
    }
}
