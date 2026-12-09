# Serwer map hpserwer

Maszyna: HP EliteDesk 800 G3 Mini, Ubuntu 24.04, Tailscale 100.67.34.122, 7,6 GB RAM (drugą kość planowano). Dostęp tylko właściciela i jego Claude Code.

## Struktura
`~/zestaw_budowania` (`mapy.sh`, `mapy.py`, `systemd/uruchom_miesiecznie.sh` z listą `KRAJE_AUTOMAT`), użytkownikowy timer `mapy-miesiecznie.timer` (Linger włączony), katalog roboczy `~/test_mapy` (nginx port 8088, token). Telefon pobiera mapy przez aktualizację (gałąź Nawigacji `mapy-z-serwera`).

## Pomiary
Łotwa: 3 min 36 s, szczyt 3,6 GB RAM. Holandia `--bez-grafu`: szacunek 22 min, szczyt 4,2 GB, 6,2 GB dysku. Graf tras (5 krajów) wymaga dużo więcej RAM i nie jest ruszany na tym serwerze. Telefon ma graf dla NL, DE, PL, LT, LV; aktualizacja pakietu LV bez grafu działa (potwierdzone 9.12.2026).

## Plan
1. Holandia `--bez-grafu`, potem `KRAJE_AUTOMAT="LV NL"` (zatwierdza właściciel w Claude Code na serwerze).
2. Polska po pomiarze RAM.
3. Poprawka README_timer.md.
Starsze otwarte: druga kość RAM, Samba, BIOS „After Power Loss: Power On”, pełny test budowy i graf pozostałych krajów.
