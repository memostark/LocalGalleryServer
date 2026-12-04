package com.guillermonegrete.gallery.data

import com.guillermonegrete.gallery.tags.data.TagFolder
import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToMany
import jakarta.persistence.OneToMany
import jakarta.persistence.OneToOne

@Entity
data class MediaFolder(
    @Column(unique = true)
    val name: String = "",
    @OneToMany(targetEntity=MediaFile::class, mappedBy = "folder", cascade = [CascadeType.ALL], fetch = FetchType.LAZY)
    val files: MutableList<MediaFile> = mutableListOf(),
    @OneToOne
    @JoinColumn(name = "cover_file_id")
    var coverFile: MediaFile? = null,
    @ManyToMany(targetEntity = TagFolder::class, mappedBy = "folders")
    val tags: MutableSet<TagFolder> = mutableSetOf(),
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,
) {
    override fun toString(): String {
        return "{name: $name, id: $id}"
    }

    /**
     * Returns true if the tag wasn't already applied, false otherwise.
     */
    fun addTag(tag: TagFolder): Boolean {
        tag.folders.add(this)
        return tags.add(tag)
    }

    fun removeTag(tagId: Long) {
        val tag = tags.firstOrNull { it.id == tagId } ?: return
        tags.remove(tag)
        tag.folders.remove(this)
    }

    fun addFile(file: MediaFile) {
        files.add(file)
        file.folder = this
    }
}