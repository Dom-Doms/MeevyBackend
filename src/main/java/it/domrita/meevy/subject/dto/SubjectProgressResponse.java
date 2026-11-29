package it.domrita.meevy.subject.dto;

public record SubjectProgressResponse(
        Long subjectId,
        Long totalItems,
        Long completedItems
) { }