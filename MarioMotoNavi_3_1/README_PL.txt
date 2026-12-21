MarioMotoNavi © 2026 Mariusz Kulma. Wszelkie prawa zastrzeżone.

MarioMotoNavi (Android) - projekt do Android Studio

W środku znajduje się ostatnia wersja MarioMotoNavi z unikaniem wybranych dróg,
punktami pośrednimi, objazdami i nawigacją głosową. Wygląd dopasowano do telefonu.

JAK ZBUDOWAĆ APK
1. Rozpakuj ZIP.
2. Otwórz główny katalog projektu w Android Studio (File > Open).
3. Pozwól Android Studio dokonać synchronizacji Gradle i pobrać komponenty.
4. Użyj Build > Build Bundle(s) / APK(s) > Build APK(s).
5. Plik APK zostanie utworzony w app/build/outputs/apk/debug/.
6. Przenieś go na telefon i zainstaluj zgodnie z komunikatami Androida.

UWAGI
- To kod źródłowy aplikacji, nie gotowy APK. Build na urządzeniu nie był testowany.
- Połączenie internetowe wymagane jest do map i wyznaczania tras.
- Po uruchomieniu aplikacja sama sprawdza zgodę na dokładną lokalizację i włączony GPS
  oraz pyta o nie (z przejściem do ustawień, jeśli trzeba).
- Twoja pozycja (niebieska kropka, kółko dokładności, strzałka kierunku) jest widoczna na
  mapie od razu; przycisk 📍 w prawym dolnym rogu mapy centruje widok na Tobie.
- Usługi mapowe zależą od dostępności publicznych serwerów i ich zasad.
- Nawigacja nie jest certyfikowanym systemem motocyklowym: sprawdź trasę
  przed jazdą i nie obsługuj aplikacji w ruchu.
- Jeżeli zewnętrzne usługi blokują żądania CORS pochodzące z aplikacji,
  może być potrzebny własny serwer pośredniczący.
- Android WebView powinien być zaktualizowany.

Visual in this file was generated with Microsoft Copilot.

Nawigacja (wersja z poprawkami):
- "Nawiguj" otwiera mapę na całym ekranie, obróconą zgodnie z kierunkiem jazdy.
  Przycisk "Parametry" pokazuje panel (mapa się zmniejsza), "Mapa" wraca do pełnego ekranu.
  Przycisk kompasu przełącza obracanie mapy i północ u góry (wtedy mapę można przesuwać).
- Lotka: zaznacz pod celem i ustaw długość (km) - trasa wraca do punktu startu.
  Ponowne "Wyznacz trasę" losuje inną pętlę.

Offline, fotoradary, limity:
- Biblioteka mapy (Leaflet) jest wbudowana w aplikację - uruchamia się bez internetu.
- Panel "Mapy offline...": pobieranie kafelków wzdłuż trasy lub widocznego obszaru (limit 9000),
  tryb "Cała Polska" (do przybliżenia 12, limit 20000), usuwanie, pobranie bazy fotoradarów (OpenStreetMap), wczytanie ostatniej trasy.
- Wyświetlane kafelki mapy zapisują się też automatycznie.
- Bez internetu nie da się wyznaczyć nowej trasy ani wyszukać adresu.
- Fotoradary: tylko stałe, z OpenStreetMap; ostrzeżenie głosowe i baner. Brak zgłoszeń patroli.
- Limity prędkości: z tagu maxspeed w OpenStreetMap (wymaga internetu), tylko tam, gdzie są oznaczone.


Biblioteka Leaflet (BSD-2-Clause) znajduje się w app/src/main/assets/www/lib/leaflet (licencja w pliku LICENSE).
Dane map: © autorzy OpenStreetMap, kafelki: Esri / OpenTopoMap / OpenStreetMap.

Odcinkowy pomiar prędkości:
- Dane z OpenStreetMap (relacje enforcement=average_speed), pobierane razem z fotoradarami
  i zapisywane w telefonie. Liczba odcinków widoczna w panelu "Mapy offline...".
- Ostrzeżenie przed wjazdem, średnia prędkość na odcinku względem limitu i podsumowanie na końcu.

Prędkość i ograniczenie: widoczne na mapie zawsze, także bez nawigacji (dane z OpenStreetMap,
wymagają internetu). Strzałka pozycji wskazuje kierunek jazdy.
