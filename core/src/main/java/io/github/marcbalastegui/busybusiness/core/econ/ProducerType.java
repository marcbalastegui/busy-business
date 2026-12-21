package io.github.marcbalastegui.busybusiness.core.econ;

import java.util.List;
import java.util.Optional;

/**
 * A kind of village company that makes a lot (DESIGN.md 5, "productoras"): indoor farm, industrial bakery,
 * quarry, big smithy. Its workers are the villagers with its profession.
 *
 * @param id           short name ("farm", "bakery"...), also used for translation keys and logos
 * @param professionId the trade of its workers
 * @param outputs      what each worker makes a day, after feeding themselves
 * @param input        raw material, or null if it needs none
 */
public record ProducerType(String id, String professionId, List<Output> outputs, Input input) {
    public ProducerType {
        outputs = List.copyOf(outputs);
        if (outputs.isEmpty()) throw new IllegalArgumentException(id + " makes nothing");
    }

    /** @param lot units that count as one lot for the weekly minimum and the volume discounts */
    public record Output(String goodId, double unitsPerWorker, int lot) {
        public Output {
            if (unitsPerWorker <= 0 || lot < 1) throw new IllegalArgumentException("Bad output: " + goodId);
        }
    }

    /** @param perUnit units of the raw material used up by each unit made */
    public record Input(String goodId, double perUnit) {
        public Input {
            if (perUnit <= 0) throw new IllegalArgumentException("perUnit must be positive");
        }
    }

    public Optional<Output> output(String goodId) {
        return outputs.stream().filter(o -> o.goodId().equals(goodId)).findFirst();
    }
}
