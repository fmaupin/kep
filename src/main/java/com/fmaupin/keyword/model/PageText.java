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

package com.fmaupin.keyword.model;

import java.util.List;

/**
 * Text extracted from a page, with the spacing between its lines.
 *
 * @param text         lines of the page, separated by "\n"
 * @param lineSpacings distance between each line and the previous one, divided
 *                     by the font height; the first element is the spacing
 *                     between lines 1 and 2; 0 when it cannot be measured
 */
public record PageText(String text, List<Double> lineSpacings) {
}
