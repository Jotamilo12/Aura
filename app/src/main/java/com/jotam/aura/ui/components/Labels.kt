package com.jotam.aura.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.jotam.aura.R

@Composable
fun artistLabel(name: String): String = name.ifBlank { stringResource(R.string.unknown_artist) }

@Composable
fun albumLabel(name: String): String = name.ifBlank { stringResource(R.string.unknown_album) }

@Composable
fun songCountLabel(count: Int): String = pluralStringResource(R.plurals.songs_count, count, count)

@Composable
fun albumCountLabel(count: Int): String = pluralStringResource(R.plurals.albums_count, count, count)
