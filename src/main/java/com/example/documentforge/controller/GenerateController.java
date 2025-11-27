package com.example.documentforge.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.example.documentforge.model.DocumentType;
import com.example.documentforge.model.GenerationRequest;
import com.example.documentforge.model.GenerationResult;
import com.example.documentforge.service.DocumentGenerationService;

import jakarta.validation.Valid;

/**
 * Controller for document generation.
 */
@Controller
@RequestMapping("/generate")
public class GenerateController {

	private static final Logger logger = LoggerFactory.getLogger(GenerateController.class);

	private final DocumentGenerationService generationService;

	public GenerateController(DocumentGenerationService generationService) {
		this.generationService = generationService;
	}

	@PostMapping
	public String generate(@Valid GenerationRequest request, BindingResult bindingResult, Model model) {
		logger.info("Generate request: type={}, prompt={}", request.documentType(),
				request.prompt().substring(0, Math.min(50, request.prompt().length())));

		if (bindingResult.hasErrors()) {
			model.addAttribute("error", "Please provide both document type and prompt");
			model.addAttribute("documentTypes", DocumentType.values());
			return "fragments/response :: error";
		}

		try {
			GenerationResult result = generationService.generate(request);

			model.addAttribute("result", result);
			model.addAttribute("documentTypes", DocumentType.values());

			if (result.success()) {
				return "fragments/response :: success";
			}
			else {
				model.addAttribute("error", result.errorMessage());
				return "fragments/response :: error";
			}
		}
		catch (Exception e) {
			logger.error("Generation failed", e);
			model.addAttribute("error", "Failed to generate document: " + e.getMessage());
			return "fragments/response :: error";
		}
	}

}
