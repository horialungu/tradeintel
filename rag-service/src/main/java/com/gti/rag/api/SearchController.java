package com.gti.rag.api;

import com.gti.rag.eval.EvaluationService;
import com.gti.rag.retrieve.Retrieval;
import com.gti.rag.retrieve.RetrievalService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rag")
public class SearchController {

    private final RetrievalService retrieval;
    private final EvaluationService evaluation;

    public SearchController(RetrievalService retrieval, EvaluationService evaluation) {
        this.retrieval = retrieval;
        this.evaluation = evaluation;
    }

    /** Runs the golden set. mode=full (default) or mode=baseline. Index the files in sample-docs/ first. */
    @GetMapping("/eval")
    public EvaluationService.Report eval(@RequestParam(defaultValue = "full") String mode) {
        return evaluation.run(mode);
    }

    @PostMapping("/search")
    public Retrieval.Result search(@RequestBody Retrieval.Request request) {
        return retrieval.search(request.query(), request.filters());
    }
}
