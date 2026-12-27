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

package com.fmaupin.keyword.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.Order;

import com.fmaupin.keyword.exceptions.KeywordException;
import com.fmaupin.keyword.model.ProcessingContext;

class PipelineTest {

    private final List<String> executed = new ArrayList<>();

    @Test
    void executesStepsInTheOrderOfTheirAnnotation() throws KeywordException {
        ProcessingContext context = new ProcessingContext();

        ProcessingContext result = new Pipeline(new ArrayList<>(List.of(new Second(), new First()))).execute(context);

        assertThat(executed).containsExactly("first", "second");
        assertThat(result).isSameAs(context);
    }

    @Test
    void stopsAtTheFirstStepInError() {
        Pipeline pipeline = new Pipeline(new ArrayList<>(List.of(new Second(), new Failing())));

        assertThatThrownBy(() -> pipeline.execute(new ProcessingContext()))
                .isInstanceOf(KeywordException.class)
                .hasMessage("failure");
        assertThat(executed).isEmpty();
    }

    @Order(1)
    private class First implements PipelineStep<ProcessingContext, ProcessingContext> {
        @Override
        public ProcessingContext process(ProcessingContext ctx) {
            executed.add("first");
            return ctx;
        }
    }

    @Order(2)
    private class Second implements PipelineStep<ProcessingContext, ProcessingContext> {
        @Override
        public ProcessingContext process(ProcessingContext ctx) {
            executed.add("second");
            return ctx;
        }
    }

    @Order(1)
    private static class Failing implements PipelineStep<ProcessingContext, ProcessingContext> {
        @Override
        public ProcessingContext process(ProcessingContext ctx) throws KeywordException {
            throw new KeywordException("failure");
        }
    }
}
