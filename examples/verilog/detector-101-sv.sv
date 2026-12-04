// Detector de la secuencia 1-0-1 (maquina de Mealy) escrito en SystemVerilog,
// como se usa en clase: tipo enumerado, logic, always_ff y always_comb.
module detector_101_sv (
    input  logic clk,
    input  logic reset,
    input  logic x,
    output logic z
);
    typedef enum logic [1:0] {S0, S1, S2} state_t;

    state_t state, next_state;

    // Registro de estado: cambia en cada flanco de subida del reloj.
    always_ff @(posedge clk or posedge reset) begin
        if (reset)
            state <= S0;
        else
            state <= next_state;
    end

    // Logica del estado siguiente.
    always_comb begin
        unique case (state)
            S0:      next_state = x ? S1 : S0;
            S1:      next_state = x ? S1 : S2;
            S2:      next_state = x ? S1 : S0;
            default: next_state = S0;
        endcase
    end

    // Mealy: la salida depende del estado y de la entrada.
    assign z = (state == S2) && x;
endmodule
