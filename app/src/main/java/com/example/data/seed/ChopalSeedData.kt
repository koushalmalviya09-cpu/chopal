package com.example.data.seed

import com.example.data.model.PrepStation

data class SeedCategory(
    val id: String,
    val name: String,
    val sortOrder: Long,
    val prepStation: PrepStation
)

data class SeedMenuItem(
    val id: String,
    val name: String,
    val categoryId: String,
    val description: String,
    val price: Double,
    val halfPrice: Double = 0.0,
    val veg: Boolean,
    val prepStation: PrepStation,
    val modifiers: List<String>,
    val sortOrder: Long
)

data class SeedTable(
    val id: String,
    val code: String,
    val name: String,
    val zone: String,
    val capacity: Long
)

object ChopalSeedData {
    val categories = listOf(
        SeedCategory("cat_tandoor", "Tandoor Starters", 0L, PrepStation.TANDOOR),
        SeedCategory("cat_curries", "Royal Curries", 1L, PrepStation.KITCHEN),
        SeedCategory("cat_breads", "Indian Breads", 2L, PrepStation.TANDOOR),
        SeedCategory("cat_rice", "Biryani & Rice", 3L, PrepStation.KITCHEN),
        SeedCategory("cat_sides", "Accompaniments", 4L, PrepStation.KITCHEN),
        SeedCategory("cat_drinks", "Beverages & Desserts", 5L, PrepStation.BEVERAGES),
    )

    val menuItems = listOf(
        // Tandoor Starters
        SeedMenuItem(
            "item_paneer_tikka", "Paneer Tikka Angara", "cat_tandoor",
            "Smoky cottage cheese marinated in spiced hung curd & ajwain",
            320.0, 190.0, true, PrepStation.TANDOOR,
            listOf("Less Spicy", "Extra Mint Chutney", "Jain", "Extra Charred"), 1L
        ),
        SeedMenuItem(
            "item_hara_bhara", "Hara Bhara Kebab", "cat_tandoor",
            "Crisp spinach, green pea & cashew patties stuffed with paneer",
            260.0, 0.0, true, PrepStation.TANDOOR,
            listOf("Extra Chutney", "Jain", "Mild"), 2L
        ),
        SeedMenuItem(
            "item_soya_chaap", "Malai Soya Chaap", "cat_tandoor",
            "Creamy roasted soya skewers with cardamom & toasted cumin",
            280.0, 170.0, true, PrepStation.TANDOOR,
            listOf("Extra Cream", "Spicy Tadka", "Well Done"), 3L
        ),
        SeedMenuItem(
            "item_chicken_tikka", "Murgh Tikka Classic", "cat_tandoor",
            "Boneless chicken chunks charred in Kashmiri chilli marinade",
            390.0, 230.0, false, PrepStation.TANDOOR,
            listOf("Medium", "Extra Spicy", "Butter Brush"), 4L
        ),
        SeedMenuItem(
            "item_seekh_kebab", "Mutton Seekh Kebab", "cat_tandoor",
            "Hand-minced lamb skewers perfumed with clove & fresh mint",
            460.0, 0.0, false, PrepStation.TANDOOR,
            listOf("Extra Onion Rings", "Spicy", "No Butter"), 5L
        ),
        // Royal Curries
        SeedMenuItem(
            "item_dal_makhani", "Chopal Dal Makhani", "cat_curries",
            "24-hour slow-simmered black lentils finished with white butter",
            340.0, 200.0, true, PrepStation.KITCHEN,
            listOf("Extra Butter", "Less Cream", "Medium Spicy", "No Onion Garlic"), 6L
        ),
        SeedMenuItem(
            "item_paneer_lababdar", "Paneer Lababdar", "cat_curries",
            "Velvety tomato-cashew gravy with grated cottage cheese & kasuri methi",
            360.0, 210.0, true, PrepStation.KITCHEN,
            listOf("Jain", "Mild", "Extra Butter", "Spicy"), 7L
        ),
        SeedMenuItem(
            "item_kadai_paneer", "Kadai Paneer", "cat_curries",
            "Wok-tossed paneer with bell peppers & freshly pounded coriander",
            350.0, 210.0, true, PrepStation.KITCHEN,
            listOf("Less Oil", "Extra Spicy", "Jain"), 8L
        ),
        SeedMenuItem(
            "item_butter_chicken", "Old Delhi Butter Chicken", "cat_curries",
            "Tandoori chicken simmered in rich smoky makhani sauce",
            440.0, 260.0, false, PrepStation.KITCHEN,
            listOf("Boneless", "Extra Butter", "Spicy", "Mild"), 9L
        ),
        SeedMenuItem(
            "item_rogan_josh", "Kashmiri Mutton Rogan Josh", "cat_curries",
            "Tender slow-braised lamb in saffron & fennel aromatic gravy",
            520.0, 310.0, false, PrepStation.KITCHEN,
            listOf("Extra Gravy", "Spicy", "Medium"), 10L
        ),
        SeedMenuItem(
            "item_chole_pindi", "Pindi Chole", "cat_curries",
            "Amritsari chickpeas tempered with roasted cumin, ginger & amchur",
            280.0, 170.0, true, PrepStation.KITCHEN,
            listOf("Jain", "Less Oil", "Extra Ginger"), 11L
        ),
        // Breads
        SeedMenuItem(
            "item_butter_naan", "Butter Naan", "cat_breads",
            "Fluffy leavened clay-oven flatbread brushed with desi butter",
            65.0, 0.0, true, PrepStation.TANDOOR,
            listOf("Crisp", "Less Butter", "Cut in 4"), 12L
        ),
        SeedMenuItem(
            "item_garlic_naan", "Roasted Garlic Naan", "cat_breads",
            "Tandoori naan topped with charred garlic & fresh coriander",
            85.0, 0.0, true, PrepStation.TANDOOR,
            listOf("Extra Garlic", "Less Butter", "Crisp"), 13L
        ),
        SeedMenuItem(
            "item_tandoori_roti", "Tandoori Roti", "cat_breads",
            "Whole wheat flatbread baked crisp inside the clay oven",
            35.0, 0.0, true, PrepStation.TANDOOR,
            listOf("Plain", "With Butter", "Crisp"), 14L
        ),
        SeedMenuItem(
            "item_lachha_paratha", "Lachha Paratha", "cat_breads",
            "Multi-layered flaky whole wheat paratha with ghee",
            75.0, 0.0, true, PrepStation.TANDOOR,
            listOf("Pudina Flavour", "Less Ghee", "Crisp"), 15L
        ),
        SeedMenuItem(
            "item_amritsari_kulcha", "Amritsari Aloo Kulcha", "cat_breads",
            "Crisp stuffed kulcha served warm with butter & tangy chutney",
            120.0, 0.0, true, PrepStation.TANDOOR,
            listOf("Extra Butter", "Spicy Stuffing"), 16L
        ),
        // Biryani & Rice
        SeedMenuItem(
            "item_veg_biryani", "Subz Dum Biryani", "cat_rice",
            "Fragrant basmati rice slow-cooked with saffron & seasonal vegetables",
            330.0, 200.0, true, PrepStation.KITCHEN,
            listOf("With Raita", "Spicy", "Jain"), 17L
        ),
        SeedMenuItem(
            "item_chicken_biryani", "Awadhi Murgh Biryani", "cat_rice",
            "Aged basmati layered with spiced chicken, rose water & caramel onions",
            410.0, 240.0, false, PrepStation.KITCHEN,
            listOf("Extra Salan", "Spicy", "Less Ghee"), 18L
        ),
        SeedMenuItem(
            "item_jeera_rice", "Jeera Basmati Rice", "cat_rice",
            "Steamed long-grain rice tempered with toasted cumin & ghee",
            190.0, 120.0, true, PrepStation.KITCHEN,
            listOf("Less Ghee", "No Coriander"), 19L
        ),
        // Accompaniments
        SeedMenuItem(
            "item_boondi_raita", "Roasted Boondi Raita", "cat_sides",
            "Chilled spiced yogurt with crisp gram flour pearls",
            110.0, 0.0, true, PrepStation.KITCHEN,
            listOf("Sweetened", "No Chilli", "Extra Boondi"), 20L
        ),
        SeedMenuItem(
            "item_masala_papad", "Masala Papad", "cat_sides",
            "Roasted lentil crisp topped with onion, tomato & chaat masala",
            70.0, 0.0, true, PrepStation.KITCHEN,
            listOf("Fried", "Jain", "Spicy"), 21L
        ),
        SeedMenuItem(
            "item_green_salad", "Garden Fresh Salad", "cat_sides",
            "Crisp cucumber, carrot, beetroot, tomato & lime wedges",
            90.0, 0.0, true, PrepStation.KITCHEN,
            listOf("No Onion", "Extra Lime"), 22L
        ),
        // Beverages & Desserts
        SeedMenuItem(
            "item_mango_lassi", "Kesar Mango Lassi", "cat_drinks",
            "Thick hand-churned yogurt smoothie with Alphonso mango & saffron",
            140.0, 0.0, true, PrepStation.BEVERAGES,
            listOf("Less Sugar", "No Ice", "Extra Nuts"), 23L
        ),
        SeedMenuItem(
            "item_masala_chaas", "Smoked Masala Chaas", "cat_drinks",
            "Refreshing buttermilk spiced with mint, cumin & black salt",
            85.0, 0.0, true, PrepStation.BEVERAGES,
            listOf("No Ice", "Extra Spicy"), 24L
        ),
        SeedMenuItem(
            "item_lime_soda", "Fresh Lime Soda", "cat_drinks",
            "Sparkling lime cooler served sweet, salted, or mixed",
            95.0, 0.0, true, PrepStation.BEVERAGES,
            listOf("Sweet", "Salted", "Sweet & Salted", "No Ice"), 25L
        ),
        SeedMenuItem(
            "item_gulab_jamun", "Warm Gulab Jamun (2 pcs)", "cat_drinks",
            "Soft khoya dumplings steeped in cardamom saffron syrup",
            130.0, 0.0, true, PrepStation.BEVERAGES,
            listOf("With Vanilla Ice Cream", "Less Syrup"), 26L
        ),
        SeedMenuItem(
            "item_kulfi", "Malai Matka Kulfi", "cat_drinks",
            "Rich pistachio & saffron slow-reduced frozen milk dessert",
            150.0, 0.0, true, PrepStation.BEVERAGES,
            listOf("Extra Pistachio", "Falooda Top"), 27L
        )
    )

    val tables = listOf(
        SeedTable("tbl_t1", "T1", "Table 1", "Main Hall", 4L),
        SeedTable("tbl_t2", "T2", "Table 2", "Main Hall", 4L),
        SeedTable("tbl_t3", "T3", "Table 3", "Main Hall", 2L),
        SeedTable("tbl_t4", "T4", "Table 4", "Main Hall", 6L),
        SeedTable("tbl_t5", "T5", "Table 5", "Family Lounge", 6L),
        SeedTable("tbl_t6", "T6", "Table 6", "Family Lounge", 8L),
        SeedTable("tbl_t7", "T7", "Table 7", "Family Lounge", 4L),
        SeedTable("tbl_c1", "C1", "Courtyard 1", "Courtyard", 4L),
        SeedTable("tbl_c2", "C2", "Courtyard 2", "Courtyard", 4L),
        SeedTable("tbl_c3", "C3", "Courtyard 3", "Courtyard", 6L),
        SeedTable("tbl_p1", "P1", "Parcel Desk 1", "Takeaway", 1L),
        SeedTable("tbl_p2", "P2", "Parcel Desk 2", "Takeaway", 1L),
    )
}
