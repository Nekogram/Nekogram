package org.telegram.messenger.utils.tlutils;

import org.telegram.tlgen.*;

public class TLStarGiftAttributeHelper {
    private TLStarGiftAttributeHelper() {

    }

    public static TLGen_StarGiftAttributeRarity ofPermille(int permille) {
        final TLGen_StarGiftAttributeRarity_starGiftAttributeRarity rarity = new TLGen_StarGiftAttributeRarity_starGiftAttributeRarity();
        rarity.permille = permille;
        return rarity;
    }

    public static int getRarityPermille(TLGen_StarGiftAttribute attribute) {
        if (attribute.rarity instanceof TLGen_StarGiftAttributeRarity_starGiftAttributeRarity) {
            return ((TLGen_StarGiftAttributeRarity_starGiftAttributeRarity) attribute.rarity).permille;
        }
        return 0;
    }
}
