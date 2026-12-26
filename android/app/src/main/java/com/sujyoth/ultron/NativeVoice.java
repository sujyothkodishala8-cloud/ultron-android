package com.sujyoth.ultron;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Bridges Android's own SpeechRecognizer (voice in) and TextToSpeech (voice out)
 * to the dashboard's JavaScript, because Android WebView does not implement the
 * Web Speech API. The page talks to it through window.AndroidVoice.
 */
class NativeVoice {
    static final int REQ_MIC = 4201;

    private final Activity activity;
    private final WebView webView;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Bridge bridge = new Bridge();

    // ---- speech recognition state (main thread only) ----
    private SpeechRecognizer recognizer;
    private boolean listening = false;
    private int listenSession = 0;
    private String pendingLang = null;

    // ---- text-to-speech state ----
    private TextToSpeech tts;
    private volatile boolean ttsReady = false;
    private volatile boolean ttsFailed = false;
    private boolean ttsInitializing = false;
    private String pendingSpeakText = null;
    private String pendingSpeakLang = null;
    private float pendingRate = 1f;
    private float pendingPitch = 1f;
    private int pendingSpeakId = 0;

    NativeVoice(Activity activity, WebView webView) {
        this.activity = activity;
        this.webView = webView;
        initTts();
    }

    Object getBridge() {
        return bridge;
    }

    private final class Bridge {
        @JavascriptInterface
        public boolean hasSpeechRecognition() {
            try {
                return SpeechRecognizer.isRecognitionAvailable(activity);
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean hasTts() {
            return !ttsFailed;
        }

        @JavascriptInterface
        public void startListening(final String lang) {
            main.post(new Runnable() {
                @Override public void run() {
                    startListeningInternal(lang);
                }
            });
        }

        @JavascriptInterface
        public void stopListening() {
            main.post(new Runnable() {
                @Override public void run() {
                    stopListeningInternal();
                }
            });
        }

        @JavascriptInterface
        public void speak(final String text, final String lang, final float rate, final float pitch, final int id) {
            main.post(new Runnable() {
                @Override public void run() {
                    speakInternal(text, lang, rate, pitch, id);
                }
            });
        }

        @JavascriptInterface
        public void stopSpeaking() {
            main.post(new Runnable() {
                @Override public void run() {
                    stopSpeakingInternal();
                }
            });
        }
    }

    // ------------------------------------------------------------------
    // Speech recognition (voice in)
    // ------------------------------------------------------------------

    private boolean hasMicPermission() {
        return activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void startListeningInternal(String lang) {
        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            sendError("unavailable");
            return;
        }
        String useLang = (lang == null || lang.trim().isEmpty()) ? "en-IN" : lang.trim();
        if (!hasMicPermission()) {
            // Cancel anything already running, then ask for the microphone and start
            // automatically once the user allows it.
            cancelRecognition();
            pendingLang = useLang;
            activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        pendingLang = null;
        beginRecognition(useLang);
    }

    private void beginRecognition(String lang) {
        cancelRecognition();
        final int session = ++listenSession;
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(activity);
        } catch (Exception e) {
            sendError("unavailable");
            return;
        }
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {
                if (session != listenSession) return;
                listening = true;
                send("start", new JSONObject());
            }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onEvent(int eventType, Bundle params) {}

            @Override public void onError(int error) {
                if (session != listenSession) return;
                listening = false;
                JSONObject payload = new JSONObject();
                try { payload.put("code", mapError(error)); } catch (Exception ignored) {}
                send("error", payload);
                send("end", new JSONObject());
            }

            @Override public void onResults(Bundle results) {
                if (session != listenSession) return;
                listening = false;
                String text = firstResult(results);
                JSONObject payload = new JSONObject();
                try { payload.put("text", text == null ? "" : text); } catch (Exception ignored) {}
                send("result", payload);
                send("end", new JSONObject());
            }

            @Override public void onPartialResults(Bundle partialResults) {
                if (session != listenSession) return;
                String text = firstResult(partialResults);
                if (text == null || text.isEmpty()) return;
                JSONObject payload = new JSONObject();
                try { payload.put("text", text); } catch (Exception ignored) {}
                send("partial", payload);
            }
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, activity.getPackageName());
        try {
            recognizer.startListening(intent);
        } catch (Exception e) {
            listening = false;
            sendError("unavailable");
        }
    }

    private void stopListeningInternal() {
        pendingLang = null;
        cancelRecognition();
    }

    /** Invalidates the current session and aborts the recognizer without sending events. */
    private void cancelRecognition() {
        listenSession++;
        listening = false;
        if (recognizer != null) {
            try { recognizer.cancel(); } catch (Exception ignored) {}
            try { recognizer.destroy(); } catch (Exception ignored) {}
            recognizer = null;
        }
    }

    private static String firstResult(Bundle bundle) {
        if (bundle == null) return "";
        ArrayList<String> list = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (list == null || list.isEmpty()) return "";
        String first = list.get(0);
        return first == null ? "" : first;
    }

    private static String mapError(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "no-speech";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
            case SpeechRecognizer.ERROR_SERVER:
                return "network";
            case SpeechRecognizer.ERROR_AUDIO:
                return "audio-capture";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "not-allowed";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "busy";
            case SpeechRecognizer.ERROR_CLIENT:
                return "unknown";
            default:
                return "unknown";
        }
    }

    /** Called by MainActivity after the microphone permission dialog closes. */
    void onRequestPermissionsResult(int requestCode, int[] grantResults) {
        if (requestCode != REQ_MIC) return;
        boolean granted = grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (granted) {
            if (pendingLang != null) {
                String lang = pendingLang;
                pendingLang = null;
                beginRecognition(lang);
            }
        } else {
            pendingLang = null;
            if (listening) listenSession++;
            listening = false;
            sendError("not-allowed");
        }
    }

    // ------------------------------------------------------------------
    // Text to speech (voice out)
    // ------------------------------------------------------------------

    private void initTts() {
        if (tts != null || ttsInitializing || ttsFailed) return;
        ttsInitializing = true;
        try {
            tts = new TextToSpeech(activity.getApplicationContext(), new TextToSpeech.OnInitListener() {
                @Override public void onInit(int status) {
                    ttsInitializing = false;
                    if (status == TextToSpeech.SUCCESS) {
                        ttsReady = true;
                        try {
                            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                                @Override public void onStart(String utteranceId) {
                                    dispatchTts("ttsstart", parseUtteranceId(utteranceId));
                                }
                                @Override public void onDone(String utteranceId) {
                                    dispatchTts("ttsend", parseUtteranceId(utteranceId));
                                }
                                @Override public void onError(String utteranceId) {
                                    dispatchTts("ttsend", parseUtteranceId(utteranceId));
                                }
                                @Override public void onError(String utteranceId, int errorCode) {
                                    dispatchTts("ttsend", parseUtteranceId(utteranceId));
                                }
                                @Override public void onStop(String utteranceId, boolean interrupted) {
                                    // Stopped on purpose (flush or cancel) - the page has already reset itself.
                                }
                            });
                        } catch (Exception ignored) {}
                        if (pendingSpeakText != null) {
                            String text = pendingSpeakText, lang = pendingSpeakLang;
                            float rate = pendingRate, pitch = pendingPitch;
                            int id = pendingSpeakId;
                            pendingSpeakText = null;
                            performSpeak(text, lang, rate, pitch, id);
                        }
                    } else {
                        ttsFailed = true;
                        if (pendingSpeakText != null) {
                            int id = pendingSpeakId;
                            pendingSpeakText = null;
                            dispatchTts("ttsend", id);
                        }
                    }
                }
            });
        } catch (Exception e) {
            ttsInitializing = false;
            ttsFailed = true;
        }
    }

    private void speakInternal(String text, String lang, float rate, float pitch, int id) {
        if (text == null || text.trim().isEmpty() || ttsFailed) {
            dispatchTts("ttsend", id);
            return;
        }
        String clean = text.length() > 3800 ? text.substring(0, 3800) : text;
        if (!ttsReady) {
            pendingSpeakText = clean;
            pendingSpeakLang = lang;
            pendingRate = rate;
            pendingPitch = pitch;
            pendingSpeakId = id;
            initTts();
            return;
        }
        performSpeak(clean, lang, rate, pitch, id);
    }

    private void performSpeak(String text, String lang, float rate, float pitch, int id) {
        if (tts == null) {
            dispatchTts("ttsend", id);
            return;
        }
        Locale loc = parseLocale(lang);
        int available = tts.setLanguage(loc);
        if (available == TextToSpeech.LANG_MISSING_DATA || available == TextToSpeech.LANG_NOT_SUPPORTED) {
            int fallback = tts.setLanguage(Locale.US);
            if (fallback == TextToSpeech.LANG_MISSING_DATA || fallback == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault());
            }
        }
        tts.setSpeechRate(rate > 0.3f && rate < 3.0f ? rate : 1.0f);
        tts.setPitch(pitch > 0.3f && pitch < 2.0f ? pitch : 1.0f);
        int result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jv" + id);
        if (result == TextToSpeech.ERROR) {
            dispatchTts("ttsend", id);
        }
    }

    private void stopSpeakingInternal() {
        pendingSpeakText = null;
        if (tts != null) {
            try { tts.stop(); } catch (Exception ignored) {}
        }
    }

    private static Locale parseLocale(String lang) {
        if (lang == null || lang.trim().isEmpty()) return Locale.forLanguageTag("en-IN");
        String tag = lang.trim().replace('_', '-');
        Locale loc = Locale.forLanguageTag(tag);
        return loc.getLanguage().isEmpty() ? Locale.US : loc;
    }

    private static int parseUtteranceId(String utteranceId) {
        if (utteranceId == null || !utteranceId.startsWith("jv")) return 0;
        try {
            return Integer.parseInt(utteranceId.substring(2));
        } catch (Exception e) {
            return 0;
        }
    }

    private void dispatchTts(String event, int id) {
        JSONObject payload = new JSONObject();
        try { payload.put("id", id); } catch (Exception ignored) {}
        send(event, payload);
    }

    // ------------------------------------------------------------------
    // JS callback channel
    // ------------------------------------------------------------------

    private void sendError(String code) {
        JSONObject payload = new JSONObject();
        try { payload.put("code", code); } catch (Exception ignored) {}
        send("error", payload);
        send("end", new JSONObject());
    }

    private void send(String event, JSONObject payload) {
        final String js = "window.__androidVoice && window.__androidVoice("
                + JSONObject.quote(event) + "," + JSONObject.quote(payload.toString()) + ");";
        webView.post(new Runnable() {
            @Override public void run() {
                try { webView.evaluateJavascript(js, null); } catch (Exception ignored) {}
            }
        });
    }

    void shutdown() {
        cancelRecognition();
        pendingLang = null;
        pendingSpeakText = null;
        if (tts != null) {
            try { tts.stop(); } catch (Exception ignored) {}
            try { tts.shutdown(); } catch (Exception ignored) {}
            tts = null;
        }
        ttsReady = false;
    }
}
