package me.rerere.rikkahub.data.model

import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

/**
 * Sound & visual privacy level of a roleplay location so characters never unrealistically
 * overhear or see across closed/private rooms.
 */
@Serializable
enum class LocationPrivacy(val label: String, val ruleText: String) {
    OPEN(
        label = "Open Area",
        ruleText = "Voices carry easily to connected rooms; footsteps and sightlines are open.",
    ),
    NORMAL(
        label = "Standard Room",
        ruleText = "Inside is clearly visible; closed door muffles speech, open door lets sounds carry.",
    ),
    MUFFLED(
        label = "Quiet / Thick Door",
        ruleText = "Voices are mostly contained; only loud shouts or knocks carry outside.",
    ),
    PRIVATE(
        label = "Private / Locked",
        ruleText = "Strictly private space (e.g., bathroom or locked room). Nobody outside can see inside or clearly hear normal speech.",
    ),
}

/**
 * Live lock & physical access state for a single room door.
 */
@Serializable
data class RoomLockState(
    val locked: Boolean = false,
    val closed: Boolean = true,
    val lockedBy: String = "",
)

/**
 * A named location in the roleplay world map (e.g., Front Door, Inside House, My Room, Rida's Room, Bathroom).
 */
@Serializable
data class SceneLocation(
    val id: Uuid = Uuid.random(),
    val name: String = "",
    val category: String = "Indoor",
    val description: String = "",
    val connectedTo: List<String> = emptyList(),
    val soundPrivacy: LocationPrivacy = LocationPrivacy.NORMAL,
    val lighting: String = "",
    val objectsAndDetails: String = "",
    /** Whether this room/space has a lockable door (false for open hallways or outdoor street). */
    val hasLock: Boolean = true,
    /** Whether this room starts locked by default. */
    val defaultLocked: Boolean = false,
    /** Ambient temperature feel of this room (e.g., "Cool", "Warm", "Hot", "Cold", "Steamy"). */
    val temperature: String = "",
    /** Optional names of people who carry a spare key to this room (empty = only someone inside can unlock). */
    val keyHolders: List<String> = emptyList(),
)

/**
 * Live computed snapshot of the scene's current environment, surroundings, door locks, and atmosphere.
 */
@Serializable
data class SceneEnvironmentState(
    val currentLocation: String = "",
    val description: String = "",
    val timeOfDay: String = "",
    val lighting: String = "",
    val weather: String = "",
    val atmosphere: String = "",
    val ambientSounds: String = "",
    val doorState: String = "",
    val extraNotes: String = "",
    /** Live lock state of the current scene room. */
    val doorLocked: Boolean = false,
    /** Who locked the current room door (e.g., "You", "Rida", "Main Character"). */
    val lockedBy: String = "",
    /** Per-room lock state keyed by lowercased room name so every room remembers if its door is locked. */
    val roomLocks: Map<String, RoomLockState> = emptyMap(),
) {
    val isConfigured: Boolean
        get() = currentLocation.isNotBlank() ||
            description.isNotBlank() ||
            timeOfDay.isNotBlank() ||
            lighting.isNotBlank() ||
            weather.isNotBlank() ||
            atmosphere.isNotBlank() ||
            ambientSounds.isNotBlank() ||
            doorState.isNotBlank() ||
            doorLocked ||
            extraNotes.isNotBlank()

    fun lockStateOf(roomName: String): RoomLockState {
        val key = roomName.trim().lowercase()
        if (key.isNotEmpty() && key in roomLocks) return roomLocks[key]!!
        if (key.isNotEmpty() && key.equals(currentLocation.trim(), ignoreCase = true)) {
            return RoomLockState(
                locked = doorLocked || doorState.contains("lock", ignoreCase = true),
                closed = doorLocked || !doorState.contains("open", ignoreCase = true),
                lockedBy = lockedBy,
            )
        }
        return RoomLockState()
    }

    fun isRoomLocked(roomName: String = currentLocation): Boolean {
        if (roomName.isBlank()) return doorLocked || doorState.contains("lock", ignoreCase = true)
        return lockStateOf(roomName).locked
    }

    /** Compact pill summary like "My Room · 🔒 Locked · Evening". */
    fun compactSummary(): String = listOf(
        currentLocation,
        if (isRoomLocked()) "Locked" else doorState.takeIf { it.isNotBlank() }?.let { "Door: $it" }.orEmpty(),
        timeOfDay,
    ).filter { it.isNotBlank() }.joinToString(" · ")
}

/**
 * Ready-to-use home preset locations so users can start tracking real rooms in 1 tap
 * (and customize, rename, add, or delete any location freely).
 */
fun defaultHomeLocations(): List<SceneLocation> = listOf(
    SceneLocation(
        name = "Front Door",
        category = "Entrance",
        description = "Main wooden entrance door with a porch step, welcome mat, and doorbell.",
        connectedTo = listOf("Inside House", "Outside / Street"),
        soundPrivacy = LocationPrivacy.OPEN,
        lighting = "Porch light or outdoor daylight",
        objectsAndDetails = "Front door lock, peephole, shoe rack just inside, doorbell",
        hasLock = true,
        temperature = "Cool",
    ),
    SceneLocation(
        name = "Inside House",
        category = "Common Area",
        description = "Main living area right past the front door with sofa, coffee table, and family entryway.",
        connectedTo = listOf("Front Door", "Hallway", "Kitchen"),
        soundPrivacy = LocationPrivacy.OPEN,
        lighting = "Warm ceiling lights",
        objectsAndDetails = "Sofa set, coffee table, TV, curtains, entryway table",
        hasLock = false,
        temperature = "Comfortable",
    ),
    SceneLocation(
        name = "Hallway",
        category = "Corridor",
        description = "Central narrow corridor linking the living room, bedrooms, and bathroom.",
        connectedTo = listOf("Inside House", "Kitchen", "My Room", "Rida's Room", "Bathroom"),
        soundPrivacy = LocationPrivacy.OPEN,
        lighting = "Soft hallway wall light",
        objectsAndDetails = "Doors to My Room, Rida's Room, and Bathroom; creaky floorboard near doors",
        hasLock = false,
        temperature = "Comfortable",
    ),
    SceneLocation(
        name = "Kitchen",
        category = "Common Area",
        description = "Home kitchen with stove, counters, fridge, sink, and dining corner.",
        connectedTo = listOf("Inside House", "Hallway"),
        soundPrivacy = LocationPrivacy.OPEN,
        lighting = "Bright overhead light",
        objectsAndDetails = "Stove, fridge, sink, kettle, dining table, cabinets",
        hasLock = false,
        temperature = "Warm",
    ),
    SceneLocation(
        name = "My Room",
        category = "Bedroom",
        description = "Personal bedroom with bed, study desk, wardrobe, and window looking outside.",
        connectedTo = listOf("Hallway", "Bathroom"),
        soundPrivacy = LocationPrivacy.NORMAL,
        lighting = "Warm bedside lamp or window light",
        objectsAndDetails = "Bed, desk, chair, wardrobe, inside door latch/lock, window curtains",
        hasLock = true,
        temperature = "Cozy",
    ),
    SceneLocation(
        name = "Rida's Room",
        category = "Bedroom",
        description = "Rida's bedroom across the hallway with neat bed, dresser, mirror, and window.",
        connectedTo = listOf("Hallway"),
        soundPrivacy = LocationPrivacy.NORMAL,
        lighting = "Soft warm room light",
        objectsAndDetails = "Bed, study/dressing table, mirror, bookshelf, door with inside lock",
        hasLock = true,
        temperature = "Warm",
    ),
    SceneLocation(
        name = "Bathroom",
        category = "Private",
        description = "Enclosed private bathroom with sink, mirror, shower, and lockable door.",
        connectedTo = listOf("Hallway", "My Room"),
        soundPrivacy = LocationPrivacy.PRIVATE,
        lighting = "Bright cool bathroom light",
        objectsAndDetails = "Mirror, sink, towel rack, shower area, running water, lockable door",
        hasLock = true,
        temperature = "Steamy",
    ),
    SceneLocation(
        name = "Outside / Street",
        category = "Outdoor",
        description = "Outside the house by the walkway, front gate, and street.",
        connectedTo = listOf("Front Door"),
        soundPrivacy = LocationPrivacy.OPEN,
        lighting = "Natural sky / streetlights",
        objectsAndDetails = "Front gate, pavement, parked cars, trees, street sounds",
        hasLock = false,
        temperature = "Cool",
    ),
)
