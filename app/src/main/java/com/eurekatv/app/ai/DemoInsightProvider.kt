package com.eurekatv.app.ai

import com.eurekatv.app.model.VideoContext
import com.eurekatv.app.model.VideoInsight
import java.util.Locale

data class DemoScenario(
    val matchKeywords: List<String>,
    val sampleContext: VideoContext,
    val insights: List<VideoInsight>
)

/**
 * Offline demo catalog so users can immediately preview EurekaTV overlays on Google TV
 * or test automatic video-change detection before entering a Gemini API key.
 */
class DemoInsightProvider {

    private var scenarioCursor = 0

    val scenarios: List<DemoScenario> = listOf(
        DemoScenario(
            matchKeywords = listOf("interstellar", "gargantua", "nolan"),
            sampleContext = VideoContext(
                title = "Interstellar",
                subtitle = "2014 · Sci-Fi",
                artistOrChannel = "Christopher Nolan",
                sourcePackage = "com.demo.cinema",
                sourceAppLabel = "Demo Cinema",
                fingerprint = "demo|interstellar"
            ),
            insights = listOf(
                VideoInsight(
                    identifiedTitle = "Interstellar (2014)",
                    contentType = "MOVIE",
                    detectionSource = "DEMO",
                    headline = "Real Astrophysics Rendered Gargantua",
                    insight = "Physicist Kip Thorne supplied Einstein field equations to the VFX team; rendering the black hole revealed new light-bending visuals that yielded two published scientific papers.",
                    category = "SCIENCE_FACT",
                    confidence = 0.99,
                    spoilerSafe = true,
                    sourceAppLabel = "Demo Cinema"
                ),
                VideoInsight(
                    identifiedTitle = "Interstellar (2014)",
                    contentType = "MOVIE",
                    detectionSource = "DEMO",
                    headline = "500 Acres of Real Corn",
                    insight = "Instead of using CGI for Cooper's farm, Christopher Nolan had production plant 500 acres of actual corn in Alberta—and sold the harvest afterward at a profit.",
                    category = "BEHIND_THE_SCENES",
                    confidence = 0.99,
                    spoilerSafe = true,
                    sourceAppLabel = "Demo Cinema"
                ),
                VideoInsight(
                    identifiedTitle = "Interstellar (2014)",
                    contentType = "MOVIE",
                    detectionSource = "DEMO",
                    headline = "Miller's Planet Ticking Clock",
                    insight = "Listen closely to Hans Zimmer's score on the water planet: each loud tick occurs every 1.25 seconds, marking one entire day passing back on Earth.",
                    category = "EASTER_EGG",
                    confidence = 0.99,
                    spoilerSafe = true,
                    sourceAppLabel = "Demo Cinema"
                )
            )
        ),
        DemoScenario(
            matchKeywords = listOf("planet earth", "attenborough", "bbc", "nature"),
            sampleContext = VideoContext(
                title = "Planet Earth III",
                subtitle = "Coasts",
                artistOrChannel = "BBC Earth",
                sourcePackage = "com.demo.youtube",
                sourceAppLabel = "YouTube",
                fingerprint = "demo|planet earth iii"
            ),
            insights = listOf(
                VideoInsight(
                    identifiedTitle = "Planet Earth III",
                    contentType = "DOCUMENTARY",
                    detectionSource = "DEMO",
                    headline = "1,904 Days in the Field",
                    insight = "Filming Planet Earth III spanned 43 countries across six continents, using custom thermal and stabilized low-light cameras to capture nocturnal animal behavior without artificial lights.",
                    category = "BEHIND_THE_SCENES",
                    confidence = 0.98,
                    spoilerSafe = true,
                    sourceAppLabel = "YouTube"
                ),
                VideoInsight(
                    identifiedTitle = "Planet Earth III",
                    contentType = "DOCUMENTARY",
                    detectionSource = "DEMO",
                    headline = "Deep-Sea Octopus Nursery",
                    insight = "The footage of thousands of brooding pearl octopuses was filmed two miles underwater near Monterey Canyon using remotely operated research submersibles.",
                    category = "FILMING_LOCATION",
                    confidence = 0.98,
                    spoilerSafe = true,
                    sourceAppLabel = "YouTube"
                )
            )
        ),
        DemoScenario(
            matchKeywords = listOf("spirited away", "ghibli", "miyazaki", "chihiro"),
            sampleContext = VideoContext(
                title = "Spirited Away",
                subtitle = "Studio Ghibli",
                artistOrChannel = "Hayao Miyazaki",
                sourcePackage = "com.demo.netflix",
                sourceAppLabel = "Demo Stream",
                fingerprint = "demo|spirited away"
            ),
            insights = listOf(
                VideoInsight(
                    identifiedTitle = "Spirited Away (2001)",
                    contentType = "ANIME",
                    detectionSource = "DEMO",
                    headline = "Written Without a Finished Script",
                    insight = "Hayao Miyazaki started animating before the story was completed, drawing storyboards as production rolled so the film could evolve organically around Chihiro.",
                    category = "BEHIND_THE_SCENES",
                    confidence = 0.98,
                    spoilerSafe = true,
                    sourceAppLabel = "Demo Stream"
                ),
                VideoInsight(
                    identifiedTitle = "Spirited Away (2001)",
                    contentType = "ANIME",
                    detectionSource = "DEMO",
                    headline = "Inspired by a Real Bathhouse Town",
                    insight = "The glowing spirit bathhouse draws heavily from Dogo Onsen Honkan in Ehime, Japan—a wooden hot spring built in 1894 that still operates today.",
                    category = "FILMING_LOCATION",
                    confidence = 0.98,
                    spoilerSafe = true,
                    sourceAppLabel = "Demo Stream"
                )
            )
        ),
        DemoScenario(
            matchKeywords = listOf("dune", "arrakis", "villeneuve"),
            sampleContext = VideoContext(
                title = "Dune: Part Two",
                subtitle = "2024 · Sci-Fi Epic",
                artistOrChannel = "Denis Villeneuve",
                sourcePackage = "com.demo.max",
                sourceAppLabel = "Demo Cinema",
                fingerprint = "demo|dune part two"
            ),
            insights = listOf(
                VideoInsight(
                    identifiedTitle = "Dune: Part Two (2024)",
                    contentType = "MOVIE",
                    detectionSource = "DEMO",
                    headline = "Shot With Real Infrared Cameras",
                    insight = "The stark monochrome Giedi Prime arena wasn't just desaturated in post—cinematographer Greig Fraser used custom infrared-modified lenses under direct sunlight.",
                    category = "BEHIND_THE_SCENES",
                    confidence = 0.99,
                    spoilerSafe = true,
                    sourceAppLabel = "Demo Cinema"
                ),
                VideoInsight(
                    identifiedTitle = "Dune: Part Two (2024)",
                    contentType = "MOVIE",
                    detectionSource = "DEMO",
                    headline = "44 Days Riding Sandworms",
                    insight = "Filming Paul's sandworm-riding sequence took 44 days on a rotating mechanical rig in the Abu Dhabi desert with industrial fans blasting real sand across the set.",
                    category = "CAST_TRIVIA",
                    confidence = 0.99,
                    spoilerSafe = true,
                    sourceAppLabel = "Demo Cinema"
                )
            )
        ),
        DemoScenario(
            matchKeywords = listOf("kurzgesagt", "black hole", "space", "science"),
            sampleContext = VideoContext(
                title = "The Largest Black Hole in the Universe",
                subtitle = "Size Comparison",
                artistOrChannel = "Kurzgesagt – In a Nutshell",
                sourcePackage = "com.google.android.youtube.tv",
                sourceAppLabel = "YouTube",
                fingerprint = "demo|kurzgesagt black hole"
            ),
            insights = listOf(
                VideoInsight(
                    identifiedTitle = "Kurzgesagt – Black Holes",
                    contentType = "YOUTUBE",
                    detectionSource = "DEMO",
                    headline = "1,200 Hours Per Episode",
                    insight = "Each 10-minute Kurzgesagt video takes roughly 1,200 hours of research, script review with astrophysicists, custom vector illustration, and original soundtrack composition.",
                    category = "FUN_FACT",
                    confidence = 0.97,
                    spoilerSafe = true,
                    sourceAppLabel = "YouTube"
                ),
                VideoInsight(
                    identifiedTitle = "Kurzgesagt – Black Holes",
                    contentType = "YOUTUBE",
                    detectionSource = "DEMO",
                    headline = "TON 618 Dwarfs Our Solar System",
                    insight = "The ultramassive black hole TON 618 holds about 66 billion solar masses—its event horizon is wide enough to fit over 40 entire solar systems side by side.",
                    category = "SCIENCE_FACT",
                    confidence = 0.97,
                    spoilerSafe = true,
                    sourceAppLabel = "YouTube"
                )
            )
        )
    )

    fun nextSimulatedScenario(): DemoScenario {
        val scenario = scenarios[scenarioCursor % scenarios.size]
        scenarioCursor++
        return scenario
    }

    fun generateDemoInsight(
        videoContext: VideoContext?,
        previousInsights: List<String> = emptyList()
    ): VideoInsight {
        val haystack = buildString {
            append(videoContext?.title.orEmpty()).append(' ')
            append(videoContext?.subtitle.orEmpty()).append(' ')
            append(videoContext?.artistOrChannel.orEmpty()).append(' ')
            append(videoContext?.description.orEmpty())
        }.lowercase(Locale.US)

        val matchedScenario = scenarios.firstOrNull { scenario ->
            scenario.matchKeywords.any { kw -> haystack.contains(kw) }
        }

        if (matchedScenario != null) {
            val fresh = matchedScenario.insights.firstOrNull { candidate ->
                previousInsights.none { it.equals(candidate.insight, ignoreCase = true) }
            } ?: matchedScenario.insights[previousInsights.size % matchedScenario.insights.size]
            return fresh.copy(
                sourceAppLabel = videoContext?.sourceAppLabel?.ifBlank { fresh.sourceAppLabel }
                    ?: fresh.sourceAppLabel,
                timestampMs = System.currentTimeMillis()
            )
        }

        if (videoContext != null && videoContext.hasMetadata) {
            return VideoInsight(
                identifiedTitle = videoContext.displayLabel,
                contentType = "VIDEO",
                detectionSource = "DEMO",
                headline = "Detected on ${videoContext.sourceAppLabel.ifBlank { "Google TV" }}",
                insight = "Demo Mode captured \"${videoContext.title}\" in real time. Add a Gemini API key in Settings to unlock live multimodal scene recognition and trivia for every video!",
                category = "FUN_FACT",
                confidence = 0.92,
                spoilerSafe = true,
                sourceAppLabel = videoContext.sourceAppLabel,
                timestampMs = System.currentTimeMillis()
            )
        }

        val fallbackScenario = nextSimulatedScenario()
        val pick = fallbackScenario.insights.firstOrNull { candidate ->
            previousInsights.none { it.equals(candidate.insight, ignoreCase = true) }
        } ?: fallbackScenario.insights.first()
        return pick.copy(timestampMs = System.currentTimeMillis())
    }
}
