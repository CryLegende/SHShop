package org.Cry_Legende.sHShop.menus;

import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.socle.DialogBlindness;
import org.Cry_Legende.sHShop.Montants;
import org.Cry_Legende.sHShop.Reglages;
import org.Cry_Legende.sHShop.SHShop;
import org.Cry_Legende.sHShop.Textes;
import org.Cry_Legende.sHShop.catalogue.Article;
import org.Cry_Legende.sHShop.noms.RechercheFloue;
import org.Cry_Legende.socle.ViaSupport;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Saisie de texte (quantité précise, recherche) : dialogue natif du jeu (clients 1.21.6 et plus, lus par ViaVersion s'il
 * est là), ou le chat pour un client trop ancien et les joueurs Bedrock. Chaque dialogue reçoit un jeton aléatoire glissé
 * dans la clé de ses boutons ({@code shshop:<saisie>/<jeton>/<action>}) et un seul est attendu par joueur : un clic n'est
 * pris qu'une fois, avant l'expiration, s'il correspond. La réponse revient sur le fil du joueur et tout y est revérifié.
 */
public final class Saisies implements Listener {

    static final String NAMESPACE = "shshop";
    private static final String VALIDER = "valider";
    private static final String ANNULER = "annuler";
    private static final int LARGEUR = 300;
    private static final long DUREE_DIALOGUE_NS = 600_000_000_000L;
    private static final SecureRandom HASARD = new SecureRandom();
    /** Texte reçu gardé au plus, avant tout traitement (le client peut envoyer bien plus que la limite du champ). */
    static final int RECU_MAX = 64;
    static final int QUANTITE_MAX = 16;

    /** Le texte écrit, ou null si le joueur a annulé ; sur le fil du joueur. */
    interface Reponse {
        void accepter(Player joueur, String texte);
    }

    /** Ce que la saisie affiche : lignes (titre sur les deux premières), erreur, champ, boutons, invitation dans le chat. */
    private record Ecran(List<String> lignes, String erreur, String libelle, String initial, int max, String valider, String annuler,
                         String invitation) {
    }

    private record Attente(String saisie, String jeton, long expire, Reponse reponse) {
    }

    private record AttenteChat(long expire, Reponse reponse) {
    }

    private final SHShop plugin;
    private final Menus menus;
    private final DialogBlindness aveuglement;
    private final MoteurRecherche recherche = new MoteurRecherche();
    private final Map<UUID, Attente> attentes = new ConcurrentHashMap<>();
    private final Map<UUID, AttenteChat> chats = new ConcurrentHashMap<>();

    public Saisies(SHShop plugin, Menus menus, DialogBlindness aveuglement) {
        this.plugin = plugin;
        this.menus = menus;
        this.aveuglement = aveuglement;
    }

    /** Dialogue possible : activé, client assez récent, pas Bedrock (sauf réglage contraire). */
    private boolean dialogue(Player p) {
        Reglages r = plugin.reglages();
        if (!r.dialoguesActifs || (r.bedrockParLeChat && p.getUniqueId().getMostSignificantBits() == 0)) {
            return false;
        }
        try {
            return !plugin.getServer().getPluginManager().isPluginEnabled("ViaVersion") || ViaSupport.protocol(p) >= r.protocoleMinimum;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ saisies de la boutique

    /** Texte d'une recherche, borné avant tout calcul : 48 caractères et 8 mots au plus (dialogue comme chat). */
    static String couperRecherche(String texte) {
        if (texte == null) {
            return "";
        }
        String t = texte.length() > RechercheFloue.CARACTERES_MAX ? texte.substring(0, RechercheFloue.CARACTERES_MAX) : texte;
        String[] mots = t.strip().split("\\s+", RechercheFloue.MOTS_MAX + 1);
        if (mots.length > RechercheFloue.MOTS_MAX) {
            t = String.join(" ", java.util.Arrays.copyOf(mots, RechercheFloue.MOTS_MAX));
        }
        return t.strip();
    }

    /** Texte reçu, coupé dès sa réception. */
    private static String recu(String texte) {
        return texte == null ? "" : texte.length() > RECU_MAX ? texte.substring(0, RECU_MAX) : texte;
    }

    /** Quantité précise d'un article : achat ou vente de la quantité écrite ; {@code rouvrir} si annulé ou refusé. */
    public void quantite(Player p, Article a, boolean achat, Runnable apresReussite, Runnable rouvrir) {
        quantite(p, a, achat, apresReussite, rouvrir, null);
    }

    private void quantite(Player p, Article a, boolean achat, Runnable apresReussite, Runnable rouvrir, String erreur) {
        Textes t = plugin.textes();
        int max = plugin.reglages().precisMaximum;
        String nom = plugin.actions().nom(a);
        String sens = t.texte(achat ? "saisie.quantite.achat" : "saisie.quantite.vente");
        String[] r = {"objet", nom, "sens", sens, "max", Montants.nombre(max), "annuler", t.texte("saisie.chat.mot-annuler"),
                "secondes", String.valueOf(plugin.reglages().chatDelaiSecondes)};
        Ecran e = new Ecran(t.lignes("saisie.quantite.lignes", r), erreur, t.texte("saisie.quantite.champ"), "", 12,
                t.texte("saisie.quantite.valider"), t.texte("saisie.quantite.annuler"), t.texte("saisie.chat.quantite", r));
        demander(p, "quantite", e, (j, texte) -> {
            if (texte == null) {
                rouvrir.run();
                return;
            }
            int n = Montants.quantite(texte.length() > QUANTITE_MAX ? texte.substring(0, QUANTITE_MAX) : texte, max);
            if (n <= 0) {
                quantite(j, a, achat, apresReussite, rouvrir, t.texte("saisie.quantite.erreur", "max", Montants.nombre(max)));
                return;
            }
            Article actuel = plugin.prix().etat().catalogue.article(a.cle);
            if (actuel == null) {
                return;
            }
            boolean fait = achat ? plugin.actions().acheter(j, actuel, n, "menu") : plugin.actions().vendreQuantite(j, actuel, n, "menu");
            (fait ? apresReussite : rouvrir).run();
        });
    }

    /** Recherche d'un article par son nom : les résultats dans un menu. */
    public void recherche(Player p) {
        recherche(p, null);
    }

    private void recherche(Player p, String erreur) {
        Textes t = plugin.textes();
        String[] r = {"annuler", t.texte("saisie.chat.mot-annuler"), "secondes", String.valueOf(plugin.reglages().chatDelaiSecondes)};
        Ecran e = new Ecran(t.lignes("saisie.recherche.lignes", r), erreur, t.texte("saisie.recherche.champ"), "", 48,
                t.texte("saisie.recherche.valider"), t.texte("saisie.recherche.annuler"), t.texte("saisie.chat.recherche", r));
        demander(p, "recherche", e, (j, texte) -> {
            if (texte == null) {
                menus.ouvrirPrincipal(j);
                return;
            }
            String cherche = couperRecherche(texte);
            if (cherche.length() < 2) {
                recherche(j, t.texte("saisie.recherche.erreur"));
                return;
            }
            List<Article> trouves = recherche.chercher(plugin, cherche, plugin.reglages().rechercheResultats);
            if (trouves.isEmpty()) {
                t.envoyer(j, "recherche.aucun", "texte", Textes.nettoyer(cherche));
                plugin.reglages().sonRefus.jouer(j);
                menus.ouvrirPrincipal(j);
                return;
            }
            menus.ouvrirRecherche(j, cherche, trouves, 1);
        });
    }

    // ------------------------------------------------------------------ dialogue ou chat

    private void demander(Player p, String saisie, Ecran e, Reponse reponse) {
        if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof MenuShop) {
            p.closeInventory();
        }
        if (!dialogue(p)) {
            chats.put(p.getUniqueId(), new AttenteChat(System.currentTimeMillis() + plugin.reglages().chatDelaiSecondes * 1000L, reponse));
            if (e.erreur() != null && !e.erreur().isEmpty()) {
                p.sendMessage(Textes.chat(e.erreur()));
            }
            if (!e.invitation().isEmpty()) {
                p.sendMessage(Textes.chat(e.invitation()));
            }
            return;
        }
        byte[] octets = new byte[16];
        HASARD.nextBytes(octets);
        Attente a = new Attente(saisie, HexFormat.of().formatHex(octets), System.nanoTime() + DUREE_DIALOGUE_NS, reponse);
        Dialog d;
        try {
            d = construire(a, e);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "Dialogue « " + saisie + " » impossible pour " + p.getName() + " : " + ex, ex);
            return;
        }
        attentes.put(p.getUniqueId(), a);
        menus.plusTard(p, () -> {
            if (attentes.get(p.getUniqueId()) != a) {
                return;
            }
            try {
                aveuglement.show(p, d);
            } catch (RuntimeException ex) {
                attentes.remove(p.getUniqueId(), a);
                plugin.getLogger().log(Level.WARNING, "Affichage du dialogue « " + saisie + " » impossible pour " + p.getName() + " : " + ex, ex);
            }
        });
    }

    private static Dialog construire(Attente a, Ecran e) {
        List<DialogBody> corps = new ArrayList<>();
        for (int i = 0; i < e.lignes().size(); i++) {
            corps.add(DialogBody.plainMessage(Textes.LEGACY.deserialize(e.lignes().get(i)), LARGEUR));
            if (i == 1 && e.erreur() != null && !e.erreur().isEmpty()) {
                corps.add(DialogBody.plainMessage(Textes.LEGACY.deserialize(e.erreur()), LARGEUR));
            }
        }
        if (e.lignes().size() < 2 && e.erreur() != null && !e.erreur().isEmpty()) {
            corps.add(DialogBody.plainMessage(Textes.LEGACY.deserialize(e.erreur()), LARGEUR));
        }
        int max = Math.max(1, e.max());
        var champ = DialogInput.text("texte", Textes.LEGACY.deserialize(e.libelle())).width(LARGEUR).maxLength(max);
        if (e.initial() != null && !e.initial().isEmpty()) {
            // le client refuse (et déconnecte) un texte initial plus long que la limite
            champ.initial(e.initial().length() > max ? e.initial().substring(0, max) : e.initial());
        }
        // titre vide : l'icône d'avertissement du client reste seule sur sa ligne, le titre est la première ligne du corps
        DialogBase base = DialogBlindness.stayOpen(DialogBase.builder(Component.empty()))
                .canCloseWithEscape(true)
                .body(corps)
                .inputs(List.of(champ.build()))
                .build();
        ActionButton oui = ActionButton.builder(Textes.LEGACY.deserialize(e.valider()))
                .action(DialogAction.customClick(cle(a.saisie(), a.jeton(), VALIDER), null)).build();
        ActionButton non = ActionButton.builder(Textes.LEGACY.deserialize(e.annuler()))
                .action(DialogAction.customClick(cle(a.saisie(), a.jeton(), ANNULER), null)).build();
        return Dialog.create(f -> f.empty().base(base).type(DialogType.confirmation(oui, non)));
    }

    private static Key cle(String saisie, String jeton, String action) {
        return Key.key(NAMESPACE, saisie + "/" + jeton + "/" + action);
    }

    @EventHandler
    public void clic(PlayerCustomClickEvent e) {
        Key id = e.getIdentifier();
        if (!NAMESPACE.equals(id.namespace()) || !(e.getCommonConnection() instanceof PlayerGameConnection jeu)) {
            return;
        }
        Player p = jeu.getPlayer();
        String[] parts = id.value().split("/", -1);
        if (parts.length != 3 || parts[1].length() != 32 || !(VALIDER.equals(parts[2]) || ANNULER.equals(parts[2]))) {
            return;
        }
        Attente a = attentes.get(p.getUniqueId());
        if (a == null || !a.saisie().equals(parts[0])
                || !MessageDigest.isEqual(a.jeton().getBytes(StandardCharsets.UTF_8), parts[1].getBytes(StandardCharsets.UTF_8))
                || !attentes.remove(p.getUniqueId(), a)) {
            return;
        }
        boolean valide = VALIDER.equals(parts[2]);
        String texte = null;
        if (valide) {
            try {
                DialogResponseView v = e.getDialogResponseView();
                texte = recu(v == null ? "" : v.getText("texte"));
            } catch (RuntimeException ignored) {
                texte = "";
            }
        }
        boolean expire = System.nanoTime() - a.expire() >= 0;
        String reponse = texte;
        plugin.surFilDuJoueur(p, () -> {
            if (!p.isOnline()) {
                return;
            }
            if (expire) {
                aveuglement.close(p);
                plugin.textes().envoyer(p, "saisie.expire");
                return;
            }
            try {
                a.reponse().accepter(p, reponse);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "Saisie « " + parts[0] + " » de " + p.getName() + " : " + ex, ex);
            }
        });
    }

    /** Saisie dans le chat : le message n'est pas envoyé aux autres joueurs. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void chat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        AttenteChat a = chats.remove(p.getUniqueId());
        if (a == null || System.currentTimeMillis() > a.expire()) {
            // délai passé : le message part dans le chat comme les autres
            return;
        }
        e.setCancelled(true);
        String texte = recu(PlainTextComponentSerializer.plainText().serialize(e.message())).strip();
        boolean annule = texte.equalsIgnoreCase(plugin.textes().texte("saisie.chat.mot-annuler"));
        plugin.surFilDuJoueur(p, () -> {
            if (!p.isOnline()) {
                return;
            }
            if (annule) {
                plugin.textes().envoyer(p, "saisie.chat.annule");
            }
            try {
                a.reponse().accepter(p, annule ? null : texte);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "Saisie dans le chat de " + p.getName() + " : " + ex, ex);
            }
        });
    }

    @EventHandler
    public void depart(PlayerQuitEvent e) {
        attentes.remove(e.getPlayer().getUniqueId());
        chats.remove(e.getPlayer().getUniqueId());
    }

    public void vider() {
        attentes.clear();
        chats.clear();
    }
}
