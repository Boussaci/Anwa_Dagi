# Anwa Dagi

Application Android sans root, en deux écrans :

- **Appareils** : liste les appareils du réseau Wi-Fi local (adresse IP, adresse MAC quand Android la fournit, nom donné par le réseau).
- **Vitesse** : test de téléchargement, d'envoi, de latence et de gigue, avec les informations de la connexion (type, débit du lien Wi-Fi, signal).

Le bouton **Activer toutes les autorisations** demande d'un coup les autorisations nécessaires : Wi-Fi à proximité (Android 13+) et localisation (requise par Android pour les informations Wi-Fi).

## Limites

- Android 10 et plus récent masque souvent les adresses MAC des autres appareils. Dans ce cas, seule l'adresse IP est affichée.
- Le test de vitesse utilise les serveurs publics de Cloudflare : une connexion Internet est nécessaire.
- L'application ne bloque ni ne perturbe aucun appareil.

## Compilation

Le workflow `Build Anwa Dagi` compile l'APK `anwa-dagi-debug` à chaque envoi sur `main`.
