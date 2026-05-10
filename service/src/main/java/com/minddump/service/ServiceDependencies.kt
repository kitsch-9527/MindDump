package com.minddump.service

/**
 * DEPRECATED: This file is intentionally empty.
 *
 * Hilt now provides all dependencies through the singleton component.
 * CapsuleRepository and MindDumpDatabase are provided via RepositoryModule in the core module.
 * FlashNoteViewModel uses @HiltViewModel to inject CapsuleRepository directly.
 * FlashNoteOverlayActivity uses @AndroidEntryPoint to let Hilt handle ViewModel creation.
 */
object ServiceDependencies
