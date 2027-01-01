package com.reversebeat.domain.model

import java.util.UUID
import kotlin.random.Random

object PlayerRoster {
    fun add(players: List<Player>, name: String): List<Player>? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val color = PlayerColor.values().minByOrNull { candidate ->
            players.count { it.color == candidate }
        } ?: PlayerColor.Purple
        return players + Player(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            color = color,
        )
    }

    fun rename(players: List<Player>, playerId: String, name: String): List<Player>? {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || players.none { it.id == playerId }) return null
        return players.map { if (it.id == playerId) it.copy(name = trimmed) else it }
    }

    fun setAvatar(
        players: List<Player>,
        playerId: String,
        avatar: PlayerAvatar,
    ): List<Player> = players.map {
        if (it.id == playerId) it.copy(avatar = avatar) else it
    }

    fun setColor(
        players: List<Player>,
        playerId: String,
        color: PlayerColor,
    ): List<Player> = players.map {
        if (it.id == playerId) it.copy(color = color) else it
    }

    fun remove(players: List<Player>, playerId: String): List<Player> =
        players.filterNot { it.id == playerId }

    fun defaults(): List<Player> =
        (1..4).mapIndexed { index, number ->
            Player(
                id = UUID.randomUUID().toString(),
                name = "Player$number",
                avatar = PlayerAvatar.values()[index % PlayerAvatar.values().size],
                color = PlayerColor.values()[index % PlayerColor.values().size],
            )
        }
}

object GameSetupRules {
    fun manualAssignment(
        teams: List<Team>,
        playerId: String,
        targetTeamId: Int?,
    ): List<Team>? {
        val withoutPlayer = teams.map { team ->
            team.copy(playerIds = team.playerIds.filterNot { it == playerId })
        }
        if (targetTeamId == null) return withoutPlayer
        val targetIndex = withoutPlayer.indexOfFirst { it.id == targetTeamId }
        if (targetIndex < 0 || withoutPlayer[targetIndex].playerIds.size >= 2) return null
        return withoutPlayer.mapIndexed { index, team ->
            if (index == targetIndex) team.copy(playerIds = team.playerIds + playerId) else team
        }
    }

    fun randomAssignment(
        players: List<Player>,
        teams: List<Team>,
        independentJudgeId: String?,
        random: Random = Random.Default,
    ): List<Team>? {
        if (players.size < 4) return null
        if (players.map { it.id }.distinct().size != players.size) return null
        if (teams.map { it.id }.distinct().size != teams.size) return null
        val oddRoster = players.size % 2 == 1
        if (oddRoster && players.none { it.id == independentJudgeId }) return null
        if (!oddRoster && independentJudgeId != null) return null
        val eligible = players.filterNot { it.id == independentJudgeId }
        if (eligible.size != teams.size * 2) return null
        val colorPools = eligible.shuffled(random)
            .groupBy { it.color }
            .mapValues { (_, members) -> members.toMutableList() }
            .toMutableMap()
        val pairs = mutableListOf<List<String>>()
        repeat(eligible.size / 2) {
            val nonEmptyPools = colorPools.filterValues { it.isNotEmpty() }
            val largestPool = nonEmptyPools.maxByOrNull { it.value.size } ?: return null
            if (largestPool.value.size > (eligible.size / 2) - it) return null
            val otherPools = nonEmptyPools.filterKeys { it != largestPool.key }
            val partnerPool = otherPools.values.randomOrNull(random) ?: return null
            val first = largestPool.value.removeAt(largestPool.value.lastIndex)
            val second = partnerPool.removeAt(random.nextInt(partnerPool.size))
            pairs += listOf(first.id, second.id)
        }
        val shuffledPairs = pairs.shuffled(random)
        val assigned = teams.mapIndexed { index, team ->
            team.copy(playerIds = shuffledPairs[index])
        }
        return assigned.takeIf { validateLobby(players, it, independentJudgeId).isEmpty() }
    }

    fun randomEligibleJudge(
        players: List<Player>,
        activeTeam: Team,
        random: Random = Random.Default,
    ): Player? = players
        .filterNot { it.id in activeTeam.playerIds }
        .randomOrNull(random)

    fun validateLobby(
        players: List<Player>,
        teams: List<Team>,
        independentJudgeId: String?,
    ): List<String> {
        val errors = mutableListOf<String>()
        if (players.size < 4) errors += "برای شروع بازی حداقل ۴ بازیکن لازم است."
        if (players.map { it.id }.distinct().size != players.size) {
            errors += "شناسه بازیکنان باید یکتا باشد."
        }
        if (players.any { it.name.isBlank() }) errors += "نام بازیکنان نباید خالی باشد."

        val isOddRoster = players.size % 2 == 1
        val playerIds = players.mapTo(mutableSetOf()) { it.id }
        val eligiblePlayerIds = if (isOddRoster) {
            if (independentJudgeId == null || independentJudgeId !in playerIds) {
                errors += "برای تعداد فرد، یک داور مستقل انتخاب کنید."
                playerIds
            } else {
                playerIds - independentJudgeId
            }
        } else {
            if (independentJudgeId != null) {
                errors += "برای تعداد زوج، داور مستقل نباید تعیین شود."
            }
            playerIds
        }

        val expectedTeamCount = eligiblePlayerIds.size / 2
        if (teams.size != expectedTeamCount) {
            errors += "تعداد تیم‌ها با تعداد بازیکنان سازگار نیست."
        }
        if (teams.map { it.id }.distinct().size != teams.size) {
            errors += "شناسه تیم‌ها باید یکتا باشد."
        }
        if (teams.any { it.name.isBlank() }) errors += "نام تیم‌ها نباید خالی باشد."
        if (teams.any { it.playerIds.size != 2 }) {
            errors += "هر تیم باید دقیقاً دو بازیکن داشته باشد."
        }
        if (teams.any { team ->
                val members = team.playerIds.mapNotNull { id -> players.firstOrNull { it.id == id } }
                members.size == 2 && members[0].color == members[1].color
            }
        ) {
            errors += "رنگ بازیکنان هر تیم باید از هم قابل تشخیص باشد."
        }

        val assignedPlayerIds = teams.flatMap { it.playerIds }
        if (assignedPlayerIds.distinct().size != assignedPlayerIds.size) {
            errors += "هر بازیکن فقط می‌تواند عضو یک تیم باشد."
        }
        if (assignedPlayerIds.toSet() != eligiblePlayerIds) {
            errors += "همه بازیکنان واجد شرایط باید دقیقاً یک‌بار عضو تیم باشند."
        }
        return errors
    }
}
