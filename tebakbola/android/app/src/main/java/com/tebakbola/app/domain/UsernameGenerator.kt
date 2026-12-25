package com.tebakbola.app.domain

import kotlin.random.Random

private val NAMES = listOf(
    "Jago", "Raja", "Bintang", "Kapten", "Striker", "Kiper", "Garuda", "Macan", "Elang", "Banteng", "Kilat", "Juara",
)
private val SUFFIXES = listOf("Gol", "Skor", "Bola", "Tebak", "Lapangan", "Tribun")

/** Usulan username, misalnya "KaptenGol4821". Sengaja tidak memakai nama atau email Google karena tampil di klasemen. */
fun suggestUsername(random: Random = Random.Default): String =
    NAMES.random(random) + SUFFIXES.random(random) + random.nextInt(1000, 10_000)
