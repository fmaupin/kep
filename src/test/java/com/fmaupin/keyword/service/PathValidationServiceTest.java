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

package com.fmaupin.keyword.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class PathValidationServiceTest {

    private final PathValidationService service = new PathValidationService();

    @ParameterizedTest
    @ValueSource(strings = {
            "C:\\documents\\meteo.pdf",
            "C:/documents/meteo.pdf",
            "C:\\mes documents\\meteo.pdf",
            "\\\\server\\share\\meteo.pdf",
            "\\\\server\\share\\folder\\meteo.pdf",
            "/home/user/meteo.pdf" })
    void acceptsAbsolutePaths(String path) {
        assertThat(service.isValidPath(path)).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "",
            "  ",
            "meteo.pdf",
            "/home/user/",
            "/home/.hidden",
            "\\\\server\\share",
            "bad\0path.pdf" })
    void rejectsOtherPaths(String path) {
        assertThat(service.isValidPath(path)).isFalse();
    }

    @Test
    void limitsTheLengthOfEachComponent() {
        assertThat(service.isValidPath("C:\\" + "a".repeat(255))).isTrue();
        assertThat(service.isValidPath("C:\\" + "a".repeat(256))).isFalse();
        assertThat(service.isValidPath("/" + "a".repeat(255))).isTrue();
        assertThat(service.isValidPath("/" + "a".repeat(256))).isFalse();
    }
}
