// Alphamarr - reception des sauvegardes et ecriture dans Google Drive.
// Deploiement : Apps Script > Deployer > Nouveau deploiement > Application web
// Executer en tant que : Moi | Acces : Tout le monde (avec le lien)
// Copiez l'URL de deploiement et collez-la dans l'app (bouton "Sauvegarder sur Drive").
// Apres une modification de ce fichier : Deployer > Gerer les deploiements >
// modifier > Version : Nouvelle version (l'URL reste la meme).

var DOSSIER = 'Alphamarr - Sauvegardes';
var DERNIER = 'alphamarr-dernier-etat.json'; // lu par l'affichage TV (tv.html)

function doPost(e) {
  var data = JSON.parse(e.postData.contents);
  var dossier = obtenirDossier_();
  var texte = JSON.stringify(data, null, 2);
  var nom = '';
  // "Envoyer a la TV" met seulement a jour le dernier etat ; la sauvegarde garde aussi un historique.
  if (data.type !== 'tv') {
    nom = 'alphamarr-' + Utilities.formatDate(new Date(), 'Africa/Nouakchott', 'yyyy-MM-dd_HHmm') + '.json';
    dossier.createFile(nom, texte, MimeType.PLAIN_TEXT);
  }
  if (data.txs) {
    var it = dossier.getFilesByName(DERNIER);
    if (it.hasNext()) it.next().setContent(texte);
    else dossier.createFile(DERNIER, texte, MimeType.PLAIN_TEXT);
  }
  return json_({ ok: true, fichier: nom || DERNIER });
}

// Affichage TV : renvoie le dernier etat envoye par le telephone.
function doGet() {
  var it = obtenirDossier_().getFilesByName(DERNIER);
  if (!it.hasNext()) return json_({ vide: true });
  return ContentService.createTextOutput(it.next().getBlob().getDataAsString())
    .setMimeType(ContentService.MimeType.JSON);
}

function json_(o) {
  return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON);
}

function obtenirDossier_() {
  var it = DriveApp.getFoldersByName(DOSSIER);
  return it.hasNext() ? it.next() : DriveApp.createFolder(DOSSIER);
}
