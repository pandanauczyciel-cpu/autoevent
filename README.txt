AutoEvent - Fabric 1.21.11

Sterowanie:
K = wlacz/wylacz automatyczne szukanie prezentow
J = przelacz PPM/LPM (domyslnie PPM)

Mod szuka encji z custom name zawierajacym:
Prezent poz. 1 / Prezent poz. 2 / Prezent poz. 3
Wybiera najblizszy cel w zasiegu 32 blokow, obraca gracza w jego strone,
podchodzi i probuje klikac co 12 tickow.

UWAGA:
To jest projekt z kodem zrodlowym, nie gotowy plik JAR. Serwer moze reprezentowac
prezent jako encje bez custom name, albo wymagać interakcji z innym typem obiektu;
wtedy trzeba dostosowac wykrywanie. Ruch jest prosty (bez omijania scian), a LPM
jest zwyklym atakiem gracza i moze nie zadzialac na obiekty eventowe.
Nie uzywaj na serwerach, gdzie automatyzacja jest zabroniona.

Budowanie:
Zainstaluj JDK 21 i Gradle 8.14+, w folderze projektu uruchom:
gradle build
Gotowy JAR pojawi sie w build/libs/.


Automatyczne budowanie na GitHub:
1. Utworz nowe publiczne lub prywatne repozytorium na GitHub.
2. Wgraj cala zawartosc tego ZIP-a (razem z ukrytym folderem .github).
3. Otworz zakladke Actions i wybierz "Build AutoEvent".
4. Kliknij "Run workflow" (albo poczekaj na build po push).
5. Po zakonczeniu otworz zakonczony workflow i pobierz artifact
   "AutoEvent-Fabric-1.21.11". W srodku bedzie plik JAR.
