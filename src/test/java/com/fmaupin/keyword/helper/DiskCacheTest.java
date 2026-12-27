/*
 * Keyword Extractor
 *
 * Copyright (C) 2026 Fabrice Maupin
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 * See the GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.
 * If not, see <https://www.gnu.org/licenses/>.
 */

package com.fmaupin.keyword.helper;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DiskCacheTest {

    @TempDir
    private Path directory;

    @Test
    void createsItsDirectory() throws IOException {
        Path root = directory.resolve("cache").resolve("embeddings");

        new DiskCache(root);

        assertThat(root).isDirectory();
    }

    @Test
    void reloadsSavedVectorWithAnotherInstance() throws IOException {
        float[] vector = { 0.5f, -1.25f, 3f };

        new DiskCache(directory).save("key", vector);

        DiskCache cache = new DiskCache(directory);
        assertThat(cache.exists("key")).isTrue();
        assertThat(cache.load("key")).containsExactly(vector);
    }

    @Test
    void doesNotFindUnknownKey() throws IOException {
        assertThat(new DiskCache(directory).exists("unknown")).isFalse();
    }

    @Test
    void hashesTextWithSha256() throws NoSuchAlgorithmException {
        assertThat(DiskCache.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
