package fr.andariell.itemcustomizer.library;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CertificateTest {

    @Test
    void allerRetour() {
        Certificate c = new Certificate("trophee_noel", "Steve", "2026-12-04", 7);
        assertEquals(c, Certificate.decode(c.encode()));
        Certificate unnumbered = new Certificate("pain", "Alex", "2026-12-04", 0);
        assertEquals(unnumbered, Certificate.decode(unnumbered.encode()));
    }

    /** Un texte signé pour les pouvoirs d'un item ne passe jamais pour un certificat (en-têtes différents). */
    @Test
    void autresTextesRefuses() {
        assertNull(Certificate.decode(null));
        assertNull(Certificate.decode("itemcustomizer-actions v1\nid=x\njoueur=Steve\ndate=2026-12-04\nnumero=1\n"));
        assertNull(Certificate.decode("itemcustomizer-certificat v1\nid=x\ndate=2026-12-04\n"));
        assertNull(Certificate.decode("itemcustomizer-certificat v1\nid=../x\njoueur=Steve\ndate=2026-12-04\n"));
        assertNull(Certificate.decode("itemcustomizer-certificat v1\nid=x\njoueur=" + "a".repeat(100) + "\ndate=d\n"));
        assertNull(Certificate.decode("itemcustomizer-certificat v1\nid=x\njoueur=Steve\ndate=d\nnumero=abc\n"));
    }
}
