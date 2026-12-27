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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Paragraph;

/**
 * Generates the PDF documents used by the tests. See README.md in this
 * directory.
 *
 * A block starting with "#" is a title, the others are paragraphs. Blocks are
 * separated by vertical spacing only, without any artificial empty line.
 */
public class GenerateTestPdfs {

    private static final String TITLE_PREFIX = "#";

    private static final List<String> FRENCH = List.of(
            "# L'énergie solaire photovoltaïque",
            "L'énergie solaire photovoltaïque transforme le rayonnement solaire en électricité. Cette énergie "
                    + "renouvelable progresse dans toutes les régions françaises.",
            "# 1. Principe de fonctionnement",
            "Une cellule photovoltaïque contient du silicium cristallin. Le rayonnement solaire libère des "
                    + "électrons dans le silicium cristallin et crée un courant continu.",
            "# 2. Composants d'une installation",
            "Une installation photovoltaïque associe plusieurs équipements électriques.",
            "# 2.1 Les panneaux solaires",
            "Les panneaux solaires regroupent des cellules photovoltaïques. Leur rendement énergétique dépend de "
                    + "la température extérieure et de l'orientation du toit.",
            "# 2.2 L'onduleur",
            "L'onduleur convertit le courant continu en courant alternatif, compatible avec le réseau électrique "
                    + "et les appareils domestiques.",
            "# 3. Stockage de l'électricité",
            "Une batterie domestique conserve l'électricité produite pendant la journée. Le stockage électrique "
                    + "améliore l'autonomie énergétique du bâtiment.",
            "# 4. Impact environnemental",
            "Le recyclage des panneaux solaires récupère le verre et l'aluminium. L'énergie solaire réduit les "
                    + "émissions polluantes de la production électrique.");

    private static final List<String> ENGLISH = List.of(
            "# Rainwater Harvesting Systems",
            "Rainwater harvesting collects the rain that falls on a roof. This natural resource reduces the "
                    + "consumption of drinking water in dry regions.",
            "# 1. Collection principle",
            "The roof surface directs the rain towards metal gutters. A vertical pipe then carries the collected "
                    + "rainwater to the storage tank.",
            "# 2. System components",
            "A complete harvesting system combines several hydraulic components.",
            "# 2.1 The storage tank",
            "The storage tank keeps the rainwater away from light and heat. An underground tank protects the "
                    + "water quality during the summer.",
            "# 2.2 The filtration unit",
            "A mechanical filter removes leaves and solid particles. An ultraviolet lamp then destroys the "
                    + "harmful bacteria.",
            "# 3. Domestic uses",
            "Filtered rainwater supplies the washing machine and the toilets. Garden irrigation is the most "
                    + "common domestic use.",
            "# 4. Environmental benefits",
            "Rainwater harvesting limits urban flooding and soil erosion. It also preserves the groundwater "
                    + "reserves of the region.");

    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            System.err.println("Usage: GenerateTestPdfs.java <output directory>");
            System.exit(1);
        }

        Path directory = Files.createDirectories(Path.of(args[0]));

        generate(directory.resolve("sample-fr.pdf"), FRENCH);
        generate(directory.resolve("sample-en.pdf"), ENGLISH);
        generate(directory.resolve("no-text.pdf"), List.of());
    }

    private static void generate(Path file, List<String> blocks) throws IOException {
        PdfFont textFont = PdfFontFactory.createFont(StandardFonts.HELVETICA);
        PdfFont titleFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);

        try (PdfDocument pdf = new PdfDocument(new PdfWriter(file.toString()));
                Document document = new Document(pdf, PageSize.A4)) {
            pdf.addNewPage();

            for (String block : blocks) {
                boolean title = block.startsWith(TITLE_PREFIX);

                document.add(new Paragraph(title ? block.substring(TITLE_PREFIX.length()).trim() : block)
                        .setFont(title ? titleFont : textFont)
                        .setFontSize(title ? 13 : 11)
                        .setMarginBottom(10));
            }
        }

        System.out.println("Generated: " + file);
    }
}
