package com.velora.backend.entity.project;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** The single counter row that project codes are issued from. Always read with a write lock. */
@Entity
@Table(name = "project_code_counter")
@Getter
@Setter
@NoArgsConstructor
public class ProjectCodeCounter {

    public static final short ROW_ID = 1;

    @Id
    private Short id;

    @Column(name = "year", nullable = false)
    private int year;

    @Column(name = "last_number", nullable = false)
    private int lastNumber;
}
