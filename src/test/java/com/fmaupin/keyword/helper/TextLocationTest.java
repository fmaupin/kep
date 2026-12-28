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

import org.junit.jupiter.api.Test;

import com.itextpdf.kernel.geom.Vector;

class TextLocationTest {

    private static final float SPACE = 3;

    private final TextLocation text = horizontal(0, 50, 100);

    @Test
    void comparesLines() {
        assertThat(horizontal(60, 80, 100).sameLine(text)).isTrue();
        assertThat(horizontal(0, 50, 99).sameLine(text)).isFalse();
        assertThat(location(0, 100, 0, 150, 10).sameLine(text)).isFalse();
    }

    @Test
    void keepsAccentsOnTheirLine() {
        assertThat(horizontal(20, 20, 102).sameLine(text)).isTrue();
        assertThat(text.sameLine(horizontal(20, 20, 98))).isTrue();
        assertThat(horizontal(20, 20, 103).sameLine(text)).isFalse();
    }

    @Test
    void separatesWords() {
        assertThat(horizontal(52, 80, 100).isAtWordBoundary(text)).isTrue();
        assertThat(horizontal(51, 80, 100).isAtWordBoundary(text)).isFalse();
        assertThat(horizontal(40, 80, 100).isAtWordBoundary(text)).isFalse();
        assertThat(horizontal(-30, -10, 100).isAtWordBoundary(text)).isTrue();
    }

    @Test
    void doesNotSeparateAccentsFromTheirWord() {
        assertThat(horizontal(60, 60, 100).isAtWordBoundary(text)).isFalse();
        assertThat(text.isAtWordBoundary(horizontal(60, 60, 100))).isFalse();
    }

    @Test
    void dividesTheSpacingByTheLargestFontHeight() {
        assertThat(location(0, 80, 50, 80, 5).lineSpacingFrom(text)).isEqualTo(2);
        assertThat(location(0, 80, 50, 80, 20).lineSpacingFrom(text)).isEqualTo(1);
    }

    @Test
    void hasNoSpacingWhenItCannotBeMeasured() {
        assertThat(location(0, 100, 0, 150, 10).lineSpacingFrom(text)).isZero();
        assertThat(location(0, 80, 50, 80, 0).lineSpacingFrom(location(0, 100, 50, 100, 0))).isZero();
    }

    @Test
    void givesItsPosition() {
        assertThat(text.getCharSpaceWidth()).isEqualTo(SPACE);
        assertThat(text.distParallelStart()).isZero();
        assertThat(text.distParallelEnd()).isEqualTo(50);
    }

    private static TextLocation horizontal(float start, float end, float y) {
        return location(start, y, end, y, 10);
    }

    private static TextLocation location(float x1, float y1, float x2, float y2, float height) {
        return new TextLocation(new Vector(x1, y1, 1), new Vector(x2, y2, 1), SPACE, height);
    }
}
