# Otomatik eşitleme — bağımsız yöntemle çapraz değerlendirme

## (a) Doğru altyazı, ek kaymalı (cihaz akışı: her 100 dilimde karar, son dilimde final)

| Kayma | Deneme | Doğru (±0,5 sn) | Yanlış | Eşitlenemedi |
|---|---|---|---|---|
| 0 | 14 | 12 | 0 | 2 |
| +2 | 14 | 12 | 0 | 2 |
| +5 | 14 | 12 | 0 | 2 |
| -3 | 14 | 12 | 0 | 2 |
| +20 | 14 | 12 | 0 | 2 |
| -40 | 14 | 12 | 0 | 2 |
| **Toplam** | 84 | 72 / 84 (%86) | 0 | 12 |

Eşitlenemedi olan kayıtlar: dallas-s1b2-ceviri (6), orumcek-az-konusma (6)

## (b) Yanlış altyazı çapraz testi (açık altyazı yolu, mevcut eşikler)

| Ses | Deneme | Yanlış uygulama |
|---|---|---|
| Özgün ses | 1544 | 10 / 1544 (%0.65) |
| Dublajlı ses | 216 | 7 / 216 (%3.24) |
| Toplam | 1760 | 17 / 1760 (%0.97) |

Yanlış uygulananlar:

| Ses | Altyazı | Bölge | Eşleme | skor | z | alt-z | oran |
|---|---|---|---|---|---|---|---|
| dallas-s1b1-ceviri-a | dallas-s1b2-ceviri | 6/9 | 30280 × 1.0427 | 0.149 | 5.6 | 3.4 | 1.84 |
| dallas-s1b1-ceviri-a | power-s1b1 | 6/9 | -45100 × 1.0000 | 0.094 | 4.6 | 3.1 | 1.10 |
| dallas-s1b1-ceviri-a | dub-2 | 5/9 | 41020 × 0.9590 | 0.099 | 5.1 | 3.0 | 1.64 |
| dallas-s1b1-ceviri-a | power-s1b1-20dk | 6/9 | -45100 × 1.0000 | 0.094 | 4.6 | 3.1 | 1.10 |
| dallas-s1b1-ceviri-a | power-s1b1-22dk | 6/9 | -45100 × 1.0000 | 0.094 | 4.6 | 3.1 | 1.10 |
| orumcek-diyalog | joker-2 | 5/9 | -54180 × 1.0000 | 0.134 | 5.0 | 3.5 | 1.24 |
| joker-1 | dub-2 | 7/9 | 16650 × 1.0000 | 0.087 | 5.5 | 3.1 | 1.04 |
| dub-1 | dub-2 | 7/9 | 13870 × 1.0427 | 0.117 | 5.0 | 3.2 | 1.38 |
| dub-2 | cm-s1b1 | 8/9 | -29740 × 1.0000 | 0.077 | 4.6 | 2.9 | 1.10 |
| dub-2 | power-s1b1 | 2/9 | 48020 × 1.0000 | 0.126 | 5.5 | 3.4 | 1.39 |
| dub-2 | power-s1b2 | 8/9 | 47200 × 1.0000 | 0.102 | 4.6 | 3.1 | 1.31 |
| dub-2 | joker-1 | 4/9 | -52480 × 1.0417 | 0.142 | 6.2 | 4.3 | 1.55 |
| dub-2 | power-s1b1-20dk | 2/9 | 48020 × 1.0000 | 0.126 | 5.5 | 3.4 | 1.39 |
| dub-2 | power-s1b1-22dk | 2/9 | 48020 × 1.0000 | 0.126 | 5.5 | 3.4 | 1.39 |
| power-s1b1-20dk | dallas-s1b2-ceviri | 6/9 | -16170 × 1.0417 | 0.203 | 4.7 | 2.5 | 1.47 |
| power-s1b1-22dk | dallas-s1b1-ceviri-a | 7/9 | 35170 × 1.0000 | 0.112 | 4.9 | 2.9 | 1.37 |
| power-s1b1-22dk | dallas-s1b1-ceviri-b | 7/9 | 35170 × 1.0000 | 0.112 | 4.9 | 2.9 | 1.37 |

## (c) Yanlış altyazı çapraz testi, "başka altyazıya geç" eşikleriyle (z ≥ 6.0, alt-z ≥ 3.5, oran ≥ 1.5 + hız teyidi)

Aday denemesi denetleyicideki gibi tüm dinlenen sesle tek son karardır. Karşılaştırma için eski aday koşulu (son karar "uygula") da verilmiştir.

| Ses | Deneme | Eski koşulla seçilen | Yeni eşiklerle seçilen |
|---|---|---|---|
| Özgün ses | 1544 | 10 / 1544 (%1) | 0 / 1544 (%0) |
| Dublajlı ses | 216 | 7 / 216 (%3) | 1 / 216 (%0) |
| Toplam | 1760 | 17 / 1760 (%1) | 1 / 1760 (%0) |

Yeni eşiklerle seçilenler:

| Ses | Altyazı | Bölge | Eşleme | skor | z | alt-z | oran |
|---|---|---|---|---|---|---|---|
| dub-2 | joker-1 | 4/9 | -52480 × 1.0417 | 0.142 | 6.2 | 4.3 | 1.55 |
