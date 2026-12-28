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

import com.itextpdf.io.font.FontProgram;
import com.itextpdf.kernel.geom.LineSegment;
import com.itextpdf.kernel.geom.Vector;
import com.itextpdf.kernel.pdf.canvas.parser.data.TextRenderInfo;
import com.itextpdf.kernel.pdf.canvas.parser.listener.ITextChunkLocation;

/**
 * Position of a piece of text on a page.
 *
 * Same rules as the default implementation of iText, which is not public, so that
 * the extracted text is the same. The font height is added to compare the spacing
 * of lines written in different sizes.
 */
class TextLocation implements ITextChunkLocation {

    /**
     * Accents can be drawn slightly above or below their line.
     */
    private static final int MAX_ACCENT_DEVIATION = 2;

    private final Vector start;
    private final Vector end;
    private final float spaceWidth;
    private final float fontHeight;
    private final int orientation;
    private final float linePosition;
    private final float parallelStart;
    private final float parallelEnd;

    TextLocation(TextRenderInfo text, LineSegment baseline) {
        this(baseline.getStartPoint(), baseline.getEndPoint(), text.getSingleSpaceWidth(),
                text.getAscentLine().getStartPoint().subtract(text.getDescentLine().getStartPoint()).length());
    }

    TextLocation(Vector start, Vector end, float spaceWidth, float fontHeight) {
        this.start = start;
        this.end = end;
        this.spaceWidth = spaceWidth;
        this.fontHeight = fontHeight;

        Vector direction = isEmpty() ? new Vector(1, 0, 0) : end.subtract(start).normalize();
        orientation = (int) FontProgram.convertGlyphSpaceToTextSpace(
                Math.atan2(direction.get(Vector.I2), direction.get(Vector.I1)));
        linePosition = start.subtract(new Vector(0, 0, 1)).cross(direction).get(Vector.I3);
        parallelStart = direction.dot(start);
        parallelEnd = direction.dot(end);
    }

    /**
     * @return distance from the line of the previous text, divided by the font
     *         height; 0 if the texts do not have the same orientation
     */
    double lineSpacingFrom(TextLocation previous) {
        float height = Math.max(fontHeight, previous.fontHeight);

        if (orientation != previous.orientation || height == 0) {
            return 0;
        }

        return Math.abs(linePosition - previous.linePosition) / height;
    }

    @Override
    public boolean sameLine(ITextChunkLocation other) {
        if (orientation != other.orientationMagnitude()) {
            return false;
        }

        int deviation = Math.abs(distPerpendicular() - other.distPerpendicular());

        return deviation == 0
                || (deviation <= MAX_ACCENT_DEVIATION && (isEmpty() || isEmpty(other)));
    }

    @Override
    public boolean isAtWordBoundary(ITextChunkLocation previous) {
        // an accent does not start a new word
        if (isEmpty() || isEmpty(previous)) {
            return false;
        }

        // negative when the texts overlap
        float distance = Math.max(distanceFromEndOf(previous), previous.distanceFromEndOf(this));

        return distance > spaceWidth / 2;
    }

    @Override
    public float distanceFromEndOf(ITextChunkLocation other) {
        return parallelStart - other.distParallelEnd();
    }

    private boolean isEmpty() {
        return isEmpty(this);
    }

    private static boolean isEmpty(ITextChunkLocation location) {
        return location.getStartLocation().equals(location.getEndLocation());
    }

    @Override
    public Vector getStartLocation() {
        return start;
    }

    @Override
    public Vector getEndLocation() {
        return end;
    }

    @Override
    public float getCharSpaceWidth() {
        return spaceWidth;
    }

    @Override
    public int orientationMagnitude() {
        return orientation;
    }

    @Override
    public int distPerpendicular() {
        return (int) linePosition;
    }

    @Override
    public float distParallelStart() {
        return parallelStart;
    }

    @Override
    public float distParallelEnd() {
        return parallelEnd;
    }
}
