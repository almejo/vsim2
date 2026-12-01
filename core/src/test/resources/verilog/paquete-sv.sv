// SystemVerilog con un paquete: el tipo enumerado de los estados vive en el paquete y el modulo lo importa.
package estados_pkg;
    typedef enum logic [1:0] {IDLE, RUN, DONE} fase_t;
endpackage

module paquete_sv
    import estados_pkg::*;
(
    input  logic clk,
    input  logic reset,
    input  logic start,
    output logic ocupado
);
    fase_t fase;

    always_ff @(posedge clk or posedge reset) begin
        if (reset)
            fase <= IDLE;
        else begin
            case (fase)
                IDLE:    fase <= start ? RUN : IDLE;
                RUN:     fase <= DONE;
                DONE:    fase <= IDLE;
                default: fase <= IDLE;
            endcase
        end
    end

    assign ocupado = (fase == RUN);
endmodule
