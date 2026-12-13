package com.feather.battery.watch;

import android.content.Context;
import android.content.pm.ApplicationInfo;

import com.feather.battery.core.Apps;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 기술 이름을 쉬운 말로 풀고, 왜 배터리·위치를 썼는지 짐작하는 말을 만듦 */
public final class Reasons {
    private Reasons() {}

    /** 전력 항목 이름 → 쉬운 말 */
    public static String component(String k) {
        switch (k) {
            case "cpu":
                return "계산(CPU)";
            case "wakelock":
                return "폰 깨워 두기";
            case "gnss":
            case "gps":
                return "GPS 위치 확인";
            case "mobile_radio":
                return "모바일 데이터 통신";
            case "wifi":
                return "와이파이 통신";
            case "sensors":
                return "센서";
            case "audio":
                return "소리 재생";
            case "video":
                return "동영상 재생";
            case "camera":
                return "카메라";
            case "bluetooth":
                return "블루투스";
            case "screen":
                return "화면 켜기";
            case "flashlight":
                return "손전등";
            case "memory":
                return "메모리";
            case "phone":
                return "통화";
            default:
                return null;
        }
    }

    // 작업 이름 속 낱말 → 무엇을 하는 작업인지 (앞쪽이 우선)
    private static final String[][] WORDS = {
            {"geofence", "장소 도착·출발 감지"},
            {"location", "위치 확인"}, {"gps", "위치 확인"}, {"nlp", "위치 확인"}, {"fused", "위치 확인"}, {"lbs", "위치 확인"},
            {"upload", "업로드"}, {"download", "다운로드"}, {"backup", "백업"}, {"restore", "복원"},
            {"sync", "데이터 동기화"},
            {"push", "푸시 알림 연결 유지"}, {"fcm", "푸시 알림 연결 유지"}, {"gcm", "푸시 알림 연결 유지"},
            {"mqtt", "푸시 알림 연결 유지"}, {"keepalive", "연결 유지"}, {"heartbeat", "연결 유지"}, {"socket", "연결 유지"},
            {"xmpp", "푸시 알림 연결 유지"}, {"connection", "연결 유지"},
            {"ads", "광고"}, {"ad", "광고"}, {"admob", "광고"}, {"advert", "광고"},
            {"analytics", "사용 기록 전송"}, {"tracker", "사용 기록 전송"}, {"telemetry", "사용 기록 전송"},
            {"report", "기록 보내기"}, {"log", "기록 보내기"}, {"statistic", "사용 통계"}, {"crash", "오류 기록 보내기"},
            {"media", "소리·영상 재생"}, {"audio", "소리 재생"}, {"player", "소리·영상 재생"}, {"music", "음악 재생"},
            {"exoplayer", "소리·영상 재생"}, {"playback", "소리·영상 재생"},
            {"weather", "날씨 새로 고침"},
            {"refresh", "새 내용 확인"}, {"update", "새 내용 확인"}, {"fetch", "새 내용 받기"}, {"poll", "새 내용 확인"},
            {"prefetch", "미리 받아 두기"}, {"preload", "미리 받아 두기"}, {"cache", "임시 저장 정리"},
            {"notification", "알림 처리"}, {"noti", "알림 처리"}, {"message", "메시지 처리"}, {"chat", "메시지 처리"},
            {"wifi", "와이파이 검색"}, {"scan", "주변 검색"},
            {"bluetooth", "블루투스"}, {"ble", "블루투스 검색"}, {"beacon", "주변 신호 검색"},
            {"step", "걸음 수 기록"}, {"pedometer", "걸음 수 기록"}, {"health", "건강 기록"}, {"fitness", "운동 기록"},
            {"photo", "사진 정리·올리기"}, {"image", "사진 처리"}, {"thumbnail", "미리 보기 만들기"},
            {"camera", "카메라"}, {"alarm", "알람"}, {"reminder", "알림 예약"},
            {"work", "예약 작업"}, {"worker", "예약 작업"}, {"job", "예약 작업"}, {"task", "예약 작업"},
    };

    /** 작업 이름을 낱말로 나눔 (예: com.x/.UploadWorker → com, x, upload, worker) */
    static List<String> tokens(String name) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        char prev = 0;
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            boolean alnum = Character.isLetterOrDigit(ch);
            boolean split = !alnum || (Character.isUpperCase(ch) && prev != 0 && Character.isLowerCase(prev));
            if (split && cur.length() > 0) {
                out.add(cur.toString().toLowerCase(Locale.ROOT));
                cur.setLength(0);
            }
            if (alnum) cur.append(ch);
            prev = ch;
        }
        if (cur.length() > 0) out.add(cur.toString().toLowerCase(Locale.ROOT));
        return out;
    }

    /** 작업 이름 → 쉬운 말 (모르면 null) */
    public static String meaning(String name) {
        if (name == null) return null;
        // 패키지 이름 부분은 빼고 마지막 부분 위주로 봄
        String tail = name;
        int slash = name.lastIndexOf('/');
        if (slash >= 0 && slash < name.length() - 1) tail = name.substring(slash + 1);
        List<String> t = tokens(tail);
        if (t.isEmpty()) t = tokens(name);
        for (String[] w : WORDS) {
            for (String tok : t) {
                if (tok.equals(w[0]) || (w[0].length() >= 4 && tok.startsWith(w[0]))) return w[1];
            }
        }
        if (name.startsWith("*job*")) return "예약 작업";
        if (name.startsWith("*sync*")) return "데이터 동기화";
        if (name.startsWith("*walarm*") || name.startsWith("*alarm*")) return "알람";
        return null;
    }

    /** 사람에게 보여 줄 짧은 작업 이름 (예: 예약 작업 com.x/.sync.UploadWorker → UploadWorker) */
    public static String shortName(String name) {
        String s = name;
        for (String p : new String[]{"*job*/", "*sync*/", "*walarm*:", "*alarm*:", "*gms_scheduler*/"}) {
            if (s.startsWith(p)) s = s.substring(p.length());
        }
        int slash = s.lastIndexOf('/');
        if (slash >= 0 && slash < s.length() - 1) s = s.substring(slash + 1);
        int dot = s.lastIndexOf('.');
        if (dot >= 0 && dot < s.length() - 1 && s.length() > 24) s = s.substring(dot + 1);
        if (s.length() > 40) s = s.substring(0, 39) + "…";
        return s;
    }

    // ---------------- 위치 ----------------

    private static final Map<String, String> KNOWN = new HashMap<>();

    static {
        KNOWN.put("com.google.android.gms", "구글 위치 서비스예요. 다른 앱 대신 위치를 받아 주고, 위치 정확도 높이기·내 기기 찾기·위치 기록에 써요");
        KNOWN.put("com.google.android.apps.maps", "길 안내·주변 장소 찾기에 써요");
        KNOWN.put("com.nhn.android.nmap", "길 안내·주변 장소 찾기에 써요");
        KNOWN.put("net.daum.android.map", "길 안내·주변 장소 찾기에 써요");
        KNOWN.put("com.skt.tmap.ku", "길 안내·운전 기록에 써요");
        KNOWN.put("com.locnall.KimGiSa", "길 안내에 써요");
        KNOWN.put("com.kakao.taxi", "택시·대리 호출 때 지금 위치를 알리는 데 써요");
        KNOWN.put("com.sampleapp", "배달 주소·주변 가게 찾기에 써요");
        KNOWN.put("com.fineapp.yogiyo", "배달 주소·주변 가게 찾기에 써요");
        KNOWN.put("com.coupang.mobile.eats", "배달 주소·주변 가게 찾기에 써요");
        KNOWN.put("com.coupang.mobile", "배송지 확인·지역 상품 안내에 써요");
        KNOWN.put("com.towneers.www", "동네 인증·근처 매물 보기에 써요");
        KNOWN.put("com.kakao.talk", "위치 공유·주변 정보에 써요");
        KNOWN.put("com.nhn.android.search", "날씨·주변 검색 결과에 써요");
        KNOWN.put("com.google.android.googlequicksearchbox", "날씨·주변 검색 결과에 써요");
        KNOWN.put("com.sec.android.daemonapp", "지금 있는 곳 날씨를 보여 주는 데 써요");
        KNOWN.put("com.samsung.android.fmm", "폰을 잃어버렸을 때 위치를 찾는 데 써요");
        KNOWN.put("com.samsung.android.oneconnect", "기기 찾기·집 도착 자동화에 써요");
        KNOWN.put("com.samsung.android.app.routines", "장소에 따라 켜지는 루틴에 써요");
        KNOWN.put("com.samsung.android.app.reminder", "장소 도착 알림에 써요");
        KNOWN.put("com.sec.android.app.shealth", "운동 경로·걸음 기록에 써요");
        KNOWN.put("com.instagram.android", "위치 태그·맞춤 광고·추천에 써요");
        KNOWN.put("com.facebook.katana", "위치 태그·맞춤 광고·추천에 써요");
        KNOWN.put("com.android.chrome", "웹사이트가 위치를 물어볼 때 써요");
        KNOWN.put("com.sec.android.app.sbrowser", "웹사이트가 위치를 물어볼 때 써요");
        KNOWN.put("com.life360.android.safetymapd", "가족 위치 공유에 써요");
        KNOWN.put("com.strava", "운동 경로 기록에 써요");
    }

    /** 앱 종류로 본 흔한 위치 사용 이유 */
    public static String commonLocationReason(Context c, String pkg) {
        String k = KNOWN.get(pkg);
        if (k != null) return k;
        String label = Apps.label(c, pkg);
        String l = label.toLowerCase(Locale.ROOT);
        if (l.contains("날씨") || l.contains("weather")) return "지금 있는 곳 날씨를 보여 주는 데 써요";
        if (l.contains("지도") || l.contains("맵") || l.contains("내비") || l.contains("navi") || l.contains("map"))
            return "길 안내·주변 장소 찾기에 써요";
        if (l.contains("배달") || l.contains("택시") || l.contains("delivery")) return "주소 확인·호출 위치에 써요";
        if (l.contains("은행") || l.contains("뱅크") || l.contains("bank") || l.contains("페이") || l.contains("pay")
                || l.contains("카드") || l.contains("증권"))
            return "이상 거래 확인·주변 지점·혜택 안내에 써요. 보통 앱을 쓸 때만 있으면 돼요";
        if (l.contains("쇼핑") || l.contains("마트") || l.contains("shop")) return "가까운 매장·지역 상품 안내, 맞춤 광고에 써요";
        if (l.contains("헬스") || l.contains("런") || l.contains("run") || l.contains("fit")) return "운동 경로 기록에 써요";
        if (l.contains("카메라") || l.contains("camera") || l.contains("사진") || l.contains("photo")) return "사진에 찍은 장소를 남기는 데 써요";
        ApplicationInfo ai = Apps.info(c, pkg);
        if (ai != null) {
            switch (ai.category) {
                case ApplicationInfo.CATEGORY_MAPS:
                    return "길 안내·주변 장소 찾기에 써요";
                case ApplicationInfo.CATEGORY_SOCIAL:
                    return "위치 태그·친구 추천·맞춤 광고에 써요";
                case ApplicationInfo.CATEGORY_NEWS:
                    return "지역 뉴스·날씨에 써요";
                case ApplicationInfo.CATEGORY_GAME:
                    return "지역 이벤트·맞춤 광고에 써요";
                case ApplicationInfo.CATEGORY_PRODUCTIVITY:
                    return "장소에 따른 알림에 써요";
                default:
                    break;
            }
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) return "폰 기본 기능(긴급 연락·통신 품질·내 기기 찾기 등)에 써요";
        }
        return null;
    }

    /** 위치 요청 이유를 근거와 함께 문장으로 만듦 */
    public static List<String> locationEvidence(Context c, String pkg, LocOps.Pkg op, LocReq.Pkg req, BatteryStats.Uid bs,
                                                Usage.App use, long lastUsedMs, int bgHours) {
        List<String> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        if (bgHours > 0) out.add("최근 24시간 중 " + bgHours + "개 시간대에 화면 밖에서 위치를 확인했어요");
        if (op != null) {
            if (op.bgMs >= 0) {
                String st = "fgsvc".equals(op.bgState) ? " (상주 서비스로)" : "";
                out.add("화면 밖에서 마지막으로 확인: " + com.feather.battery.core.Fmt.ago(op.bgMs) + st);
            } else if (op.lastMs >= 0) {
                out.add("마지막 위치 확인: " + com.feather.battery.core.Fmt.ago(op.lastMs) + " (앱을 쓰는 중)");
            }
            out.add(op.fine ? "정확한 위치(GPS급)를 받아요" : "대략적인 위치(동네 수준)를 받아요");
            if (op.highPower) out.add("지금도 배터리를 많이 쓰는 고정밀 위치를 계속 받는 중이에요"
                    + (op.highPowerDur > 60_000 ? " (" + com.feather.battery.core.Fmt.dur(op.highPowerDur) + "째)" : ""));
            else if (op.running) out.add("지금도 위치를 계속 받는 중이에요");
            else if (op.highPowerDur > 60_000) out.add("최근 고정밀 위치를 " + com.feather.battery.core.Fmt.dur(op.highPowerDur) + " 동안 받았어요");
            if (op.proxied) out.add("구글 Play 서비스를 거쳐 받았어요 (앱이 부탁하면 구글 서비스가 대신 받아 줌)");
            if (!op.tags.isEmpty()) {
                Set<String> words = new LinkedHashSet<>();
                for (String t : op.tags) {
                    String m = meaning(t);
                    words.add(m != null ? t + "(" + m + ")" : t);
                }
                out.add("앱이 붙인 용도 이름: " + join(words));
            }
        }
        if (req != null) {
            if (req.nowInterval > 0) {
                String q = quality(req.nowQuality);
                out.add("지금 " + com.feather.battery.core.Fmt.every(req.nowInterval) + " " + (q == null ? "" : q + " ") + "위치를 요청하고 있어요");
            }
            if (req.activeMs > 0) {
                long bg = Math.max(0, req.activeMs - req.fgMs);
                out.add("폰이 켜진 뒤 위치를 받은 시간 " + com.feather.battery.core.Fmt.dur(req.activeMs)
                        + (bg > 60_000 ? " (그중 화면 밖 " + com.feather.battery.core.Fmt.dur(bg) + ")" : "")
                        + (req.locations > 0 ? ", 받은 위치 " + req.locations + "번" : ""));
            }
            if (req.minInterval > 0 && req.minInterval < 60_000) out.add("가장 잦을 때 " + com.feather.battery.core.Fmt.every(req.minInterval) + " 요청했어요");
        }
        if (bs != null && bs.gpsMs > 60_000) out.add("마지막 충전 뒤 GPS를 " + com.feather.battery.core.Fmt.dur(bs.gpsMs) + " 켰어요");
        if (use != null && !use.services.isEmpty() && use.fgsMs > 60_000) {
            String svc = topKey(use.services);
            String m = meaning(svc);
            out.add("상주 서비스 '" + svc + "'" + (m != null ? "(" + m + ")" : "") + "를 " + com.feather.battery.core.Fmt.dur(use.fgsMs)
                    + " 켜 뒀어요 (알림창에 계속 떠 있는 서비스)");
        }
        if (lastUsedMs > 0) {
            long idle = now - lastUsedMs;
            if (idle > 86_400_000L) out.add("앱을 마지막으로 연 지 " + com.feather.battery.core.Fmt.dur(idle) + " 지났어요");
        } else if (lastUsedMs == 0) {
            out.add("최근 30일 동안 이 앱을 연 기록이 없어요");
        }
        if (Apps.hasPerm(c, pkg, "android.permission.ACCESS_BACKGROUND_LOCATION")) out.add("위치 권한이 '항상 허용'이에요");
        return out;
    }

    /** 결론 한 줄 */
    public static String locationVerdict(Context c, String pkg, LocOps.Pkg op, long lastUsedMs, int bgHours, boolean background) {
        // lastUsedMs: 시각(>0), 30일 동안 기록 없음(0), 알 수 없음(<0)
        long idle = lastUsedMs > 0 ? System.currentTimeMillis() - lastUsedMs : lastUsedMs == 0 ? Long.MAX_VALUE : 0;
        if ((op != null && op.bgMs >= 0 || bgHours > 0) && idle > 86_400_000L)
            return "앱을 열지 않았는데도 위치를 확인하고 있어요. 꼭 필요한 앱이 아니면 위치를 '앱 사용 중에만 허용'으로 바꾸세요";
        if (op != null && op.highPower && op.bgMs >= 0 && op.bgMs < 10 * 60_000L)
            return "화면 밖에서 배터리를 많이 쓰는 정확한 위치(GPS)를 계속 받고 있어요. 길 안내·운동 기록 중이 아니라면 '앱 사용 중에만 허용'으로 바꾸세요";
        if (bgHours >= 3)
            return "화면을 안 볼 때도 자주 위치를 확인해요. 길 안내·가족 위치 공유처럼 꼭 필요한 앱이 아니면 '앱 사용 중에만 허용'을 권해요";
        if (background)
            return "'항상 허용'이라 화면 밖에서도 위치를 볼 수 있어요. 필요 없으면 '앱 사용 중에만 허용'으로 바꾸세요";
        return "앱을 쓸 때만 위치를 확인해요. 그대로 둬도 괜찮아요";
    }

    public static String quality(String q) {
        if (q == null) return null;
        switch (q) {
            case "HIGH_ACCURACY":
                return "정확한(GPS)";
            case "BALANCED":
                return "보통 정확도의";
            case "LOW_POWER":
                return "대략적인";
            default:
                return null;
        }
    }

    // ---------------- 배터리 ----------------

    /** 배터리 사용 이유 (중요한 순) */
    public static List<String[]> batteryCauses(BatteryStats.Uid u, Usage.App use) {
        List<String[]> out = new ArrayList<>();
        if (u == null) {
            if (use != null && use.fgsMs > 60_000) {
                String svc = topKey(use.services);
                out.add(new String[]{"상주 서비스를 켜 둠", "'" + svc + "' " + com.feather.battery.core.Fmt.dur(use.fgsMs)
                        + (use.fgsOffMs > 60_000 ? " (화면 꺼진 동안 " + com.feather.battery.core.Fmt.dur(use.fgsOffMs) + ")" : "")});
            }
            return out;
        }
        if (u.wakeMs > 60_000) {
            String detail = "모두 " + com.feather.battery.core.Fmt.dur(u.wakeMs);
            if (!u.wakelocks.isEmpty()) {
                BatteryStats.Named w = u.wakelocks.get(0);
                String m = meaning(w.name);
                detail += " · 가장 긴 것 '" + shortName(w.name) + "'" + (m != null ? "(" + m + ")" : "") + " " + com.feather.battery.core.Fmt.dur(w.ms);
            }
            out.add(new String[]{"화면이 꺼져도 폰을 깨워 둠", detail});
        }
        if (u.jobMs + u.syncMs > 60_000) {
            List<BatteryStats.Named> all = new ArrayList<>(u.jobs);
            all.addAll(u.syncs);
            all.sort((a, b) -> Long.compare(b.ms, a.ms));
            String detail = "모두 " + com.feather.battery.core.Fmt.dur(u.jobMs + u.syncMs);
            if (!all.isEmpty()) {
                BatteryStats.Named j = all.get(0);
                String m = meaning(j.name);
                detail += " · 가장 긴 것 '" + shortName(j.name) + "'" + (m != null ? "(" + m + ")" : "") + " " + com.feather.battery.core.Fmt.dur(j.ms)
                        + (j.count > 0 ? ", " + j.count + "번" : "");
            }
            out.add(new String[]{"뒤에서 예약 작업을 돌림", detail});
        }
        if (u.alarms >= 20) {
            String detail = u.alarms + "번";
            if (!u.alarmList.isEmpty()) {
                BatteryStats.Named a = u.alarmList.get(0);
                String m = meaning(a.name);
                detail += " · 가장 많은 것 '" + shortName(a.name) + "'" + (m != null ? "(" + m + ")" : "") + " " + a.count + "번";
            }
            out.add(new String[]{"알람으로 폰을 깨움", detail});
        }
        if (u.gpsMs > 60_000) out.add(new String[]{"GPS를 켬", com.feather.battery.core.Fmt.dur(u.gpsMs)});
        if (u.cpuMs > 5 * 60_000) out.add(new String[]{"계산(CPU)을 많이 함", com.feather.battery.core.Fmt.dur(u.cpuMs)});
        if (u.mobileBytes + u.wifiBytes > 20L * 1024 * 1024) {
            out.add(new String[]{"데이터를 주고받음", com.feather.battery.core.Fmt.bytes(u.mobileBytes + u.wifiBytes)
                    + (u.mobileBytes > 1024 * 1024 ? " (모바일 데이터 " + com.feather.battery.core.Fmt.bytes(u.mobileBytes) + ")" : "")});
        }
        if (u.fgsMs > 10 * 60_000) {
            String svc = use != null && !use.services.isEmpty() ? " '" + topKey(use.services) + "'" : "";
            out.add(new String[]{"상주 서비스를 켜 둠", com.feather.battery.core.Fmt.dur(u.fgsMs) + svc});
        }
        if (u.audioMs > 10 * 60_000) out.add(new String[]{"소리를 재생함", com.feather.battery.core.Fmt.dur(u.audioMs)});
        if (u.videoMs > 10 * 60_000) out.add(new String[]{"동영상을 재생함", com.feather.battery.core.Fmt.dur(u.videoMs)});
        if (u.cameraMs > 60_000) out.add(new String[]{"카메라를 씀", com.feather.battery.core.Fmt.dur(u.cameraMs)});
        return out;
    }

    /** 배터리 결론 한 줄 */
    public static String batteryVerdict(BatteryStats.Uid u, double capacity, Usage.App use) {
        if (u == null) {
            if (use != null && use.fgsOffMs > 30 * 60_000)
                return "화면이 꺼진 동안에도 상주 서비스를 오래 켜 뒀어요. 필요 없으면 배터리 사용을 '제한'으로 바꾸세요";
            return "정밀 감시를 켜면 무엇에 배터리를 썼는지 자세히 볼 수 있어요";
        }
        long top = u.topMs;
        String biggest = null;
        double best = 0;
        for (Map.Entry<String, Double> e : u.comp.entrySet()) {
            if (e.getKey().equals("screen")) continue;
            if (e.getValue() > best && component(e.getKey()) != null) {
                best = e.getValue();
                biggest = e.getKey();
            }
        }
        double bg = u.bgMah();
        boolean mostlyBg = bg >= 0 && u.mahFg >= 0 ? bg > u.mahFg : bg >= 0 && u.mah > 0 ? bg / u.mah > 0.5 : top < 10 * 60_000;
        String what = biggest != null ? component(biggest) : null;
        if (mostlyBg) {
            return "화면에 띄워 쓴 시간(" + com.feather.battery.core.Fmt.dur(top) + ")보다 뒤에서 쓴 배터리가 많아요"
                    + (what != null ? " — 주로 " + what : "")
                    + ". 자주 안 쓰는 앱이면 배터리 사용을 '제한'으로 바꾸세요 (메신저는 알림이 늦게 올 수 있어요)";
        }
        return "대부분 앱을 화면에 띄워 쓰는 동안 썼어요" + (what != null ? " — 주로 " + what : "")
                + ". 쓰는 만큼 드는 배터리라 그대로 둬도 괜찮아요";
    }

    static String topKey(Map<String, Long> m) {
        String best = null;
        long v = -1;
        for (Map.Entry<String, Long> e : m.entrySet()) {
            if (e.getValue() > v) {
                v = e.getValue();
                best = e.getKey();
            }
        }
        return best == null ? "" : best;
    }

    static String join(Set<String> s) {
        StringBuilder b = new StringBuilder();
        for (String x : s) {
            if (b.length() > 0) b.append(", ");
            b.append(x);
            if (b.length() > 80) break;
        }
        return b.toString();
    }
}
