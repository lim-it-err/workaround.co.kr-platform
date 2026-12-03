package com.daehan.parcel.domain;

import com.daehan.parcel.engine.RateTable;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 운임 계산기 (구현 대상).
 * 브리핑의 규칙과 RateTable 을 써서 정산 요약을 만든다.
 * 주의: 무게와 돈은 정수(g, 원)로 다룬다.
 */
public class ShippingFeeCalculator {

    private static final int VOLUME_DIVISOR = 6000;   // 부피 기준 — 바뀔 수 있다는 공지가 있어 한 곳에 둔다
    private static final int HALF_KG = 500;
    private static final int MAX_SUM_CM = 160;
    private static final int MAX_SIDE_CM = 100;
    private static final int MAX_GRAMS = 30_000;

    private final RateTable rates = new RateTable();

    /** App.java 의 기대 출력 형식과 같은 정산 요약. 접수 불가면 그 이유 한 줄. */
    public String quote(Parcel parcel) {
        String reject = rejectReason(parcel);
        if (reject != null) {
            return "[" + parcel.name() + "] 접수 불가: " + reject;
        }
        long volume = (long) parcel.widthCm() * parcel.depthCm() * parcel.heightCm();
        long volumeGrams = volume * 1000 / VOLUME_DIVISOR;          // 내림한 g 정수
        boolean volumeHasFraction = volume * 1000 % VOLUME_DIVISOR != 0;
        long billedBase = Math.max(parcel.actualGrams(), volumeGrams + (volumeHasFraction ? 1 : 0));
        int halfUnits = (int) ((billedBase + HALF_KG - 1) / HALF_KG);

        int base = rates.baseFee(halfUnits);
        List<String> parts = new ArrayList<>();
        parts.add("기본 " + won(base));
        int total = base;
        int zone = rates.zoneSurcharge(parcel.zone());
        if (zone > 0) { parts.add("권역 " + won(zone)); total += zone; }
        if (parcel.remote()) { int r = rates.remoteSurcharge(); parts.add("도서산간 " + won(r)); total += r; }
        if (parcel.collectOnDelivery()) { int c = rates.collectOnDeliveryFee(); parts.add("착불 " + won(c)); total += c; }

        return "[" + parcel.name() + "] 부피중량 " + kgUp(volume * 1000, VOLUME_DIVISOR)
                + " / 실중량 " + kgUp(parcel.actualGrams(), 1)
                + " → 청구중량 " + String.format("%d.%dkg", halfUnits / 2, halfUnits % 2 * 5) + "\n"
                + String.join(" + ", parts) + " = " + won(total);
    }

    private String rejectReason(Parcel p) {
        int sum = p.widthCm() + p.depthCm() + p.heightCm();
        if (sum > MAX_SUM_CM) return "세 변의 합 " + sum + "cm 가 " + MAX_SUM_CM + "cm 를 넘습니다";
        int longest = Math.max(p.widthCm(), Math.max(p.depthCm(), p.heightCm()));
        if (longest > MAX_SIDE_CM) return "가장 긴 변 " + longest + "cm 가 " + MAX_SIDE_CM + "cm 를 넘습니다";
        if (p.actualGrams() > MAX_GRAMS) return "실중량 " + kgUp(p.actualGrams(), 1) + " 가 30kg 를 넘습니다";
        return null;
    }

    /** (numerator / denominator) g 를 kg 소수 첫째 자리로, 둘째 자리에서 올림. */
    private static String kgUp(long numerator, long denominator) {
        long tenthKg = (numerator + denominator * 100 - 1) / (denominator * 100);
        return tenthKg / 10 + "." + tenthKg % 10 + "kg";
    }

    private static String won(int amount) {
        return NumberFormat.getNumberInstance(Locale.KOREA).format(amount) + "원";
    }
}
