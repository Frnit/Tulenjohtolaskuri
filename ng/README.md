# TJ-L NG 1.3 Testi · 1301

Asenna NG-1.3-test1.apk päivityksenä NG 1.2 Testin päälle. Säilytä 1.1. Jos päivitys ei onnistu, älä poista 1.2:ta, sillä sen paikalliset valinnat voivat hävitä.

## Puhelintesti
1. Varmista päivityksen jälkeen teema, tekstikoko ja valikon puoli. Päävalikossa näkyy mallikuva.
2. Valitse Kamera ja myönnä lupa sovellusta käytettäessä. Tarkista takakameran liikkuva kuva ja sen asento pysty- ja vaakasuunnassa.
3. Siirry kotinäyttöön. Kameran tulee vapautua. Palaa sovellukseen ja valitse tarvittaessa Jatka.
4. Valitse Sulje kamera tai Androidin Takaisin. Valikon ja mallikuvan tulee palata.
5. Jos lupaa ei myönnetä, sovellus tarjoaa uutta pyyntöä tai siirtymistä asetuksiin. Sulje kamera palauttaa valikkoon.

Esikatselu on erillinen Android-näkymä, joka käyttää vanhaa android.hardware.Camera-rajapintaa. Se ei sisällä kuvausta tiedostoon, mittauksia, suuntaa, paikannusta tai lähetystä. Kuvakaappaukset on estetty esikatselussa yksityisyyden vuoksi. Näyttövalikon kirkkaussäätö koskee mallikuvaa. Sovellus pyytää vain kameran käyttöoikeuden.

## Tarkistukset
Sama sovellustunnus fi.frnit.ng.preview12 ja sama allekirjoitusvarmenne kuin testiversiossa 1201. Koonnin ja Chromiumin valikkotestien tulokset ovat mukana. Ne eivät varmista Android-asennusta, kameran toimintaa tai laitteen lupakyselyä. Tarkista nämä laitteella.

## Koonti
Linux, JDK 21, Android SDK Platform 35 ja Build Tools 35.0.0, Python 3. Määritä ANDROID_HOME, NG_KEY (yksityisen avaintiedoston polku lähdepuun ulkopuolella) ja NG_PASS. Aja bash build.sh. Uusi avain ei kelpaa jo asennetun version päivittämiseen. Alkuperäistä avainta ei toimiteta. Käyttöliittymätestit käyttävät Python Playwrightia ja Chromiumia polussa /usr/bin/chromium. Aja python3 test.py.
