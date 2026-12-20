# TJ-L NG 1.3 – pilviversion vertailupiste

Hakemiston [ng](ng/) kahdeksan tiedostoa vastaavat toimitettua NG13-source.zip-pakettia tavulleen. [Koonti ja laitetesti](ng/README.md) kuvaa testiversion käytön. Tämä juuritason tiedosto dokumentoi arkistoinnin.

Pilviversion pohja oli itsenäinen NG 1.2 Testi (1201). Pilvikansiossa ei ollut Git-historiaa, joten lähtöcommitia ei tunneta. Tämä haara alkaa omasta juuricommitista. Windows-haaran ng/camera-diagnostics-1.2 commit 4e851ae7504c02c9c67c396f82a93906d9767617 on vertailukohde. Sen sisältöä ei tuotu tähän haaraan.

## Toimitettu Android-paketti

- NG-1.3-test1.apk, fi.frnit.ng.preview12
- versionName 1.3.0-test.1, versionCode 1301
- SHA-256 379e391b512fd636feb4f754c8b0da7653478f733910e20fff361cca8b6bb138

Alkuperäinen APK läpäisi v2- ja v3-allekirjoitusten sekä kohdistuksen tarkistukset. Erilliskoonnin kaikki kahdeksan purettua APK-tiedostoa täsmäsivät alkuperäisiin, mukaan lukien classes.dex, resurssit, manifesti ja HTML. ZIP-aikaleimat ja koko paketin tarkistussumma erosivat. Binäärejä ja avaimia ei sisällytetty.

Koonti käyttää SDK:n työkaluja suoraan. Projektissa ei ollut riippuvuuksien lukitustiedostoja. Uusinta-ajossa käytettiin JDK 21:tä, Android API 35:tä, Build Tools 35.0.0:aa ja Playwright 1.62.0:aa.

## Testitulokset

ZIP-, DEX- ja HTML-tarkistukset sekä Chromium-testit menivät läpi. Näyttökoot olivat 885 × 360, 375 × 690, 568 × 320, 320 × 568, 844 × 390, 390 × 844 ja 735 × 286. Testit kattoivat teemat, tekstikoot, valikon vierityksen palautuksen, paluutoiminnon JavaScript-osan, asetusten säilymisen ja virhetilanteet sekä selaimen koko näytön tilan. Ulkoisia verkkopyyntöjä ei havaittu. Natiivikameran laitetesti on avoin.

## Paikallinen vertailu

Kun molemmat haarat on noudettu, vertaa tiedostopuita ilman yhteistä kantacommitia.

```sh
git diff --stat 4e851ae7504c02c9c67c396f82a93906d9767617 origin/ng/camera-diagnostics-1.3-cloud -- ng/
```
