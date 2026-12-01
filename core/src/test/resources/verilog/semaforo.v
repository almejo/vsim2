// Semaforo: maquina de Moore con tres estados. Cada flanco de subida pasa al siguiente.
module semaforo (
    input  clk,
    input  reset,
    output verde,
    output amarillo,
    output rojo
);
    localparam VERDE    = 2'd0;
    localparam AMARILLO = 2'd1;
    localparam ROJO     = 2'd2;

    reg [1:0] state;

    always @(posedge clk or posedge reset) begin
        if (reset)
            state <= VERDE;
        else case (state)
            VERDE:    state <= AMARILLO;
            AMARILLO: state <= ROJO;
            ROJO:     state <= VERDE;
            default:  state <= VERDE;
        endcase
    end

    // En una maquina de Moore las salidas dependen solo del estado.
    assign verde    = (state == VERDE);
    assign amarillo = (state == AMARILLO);
    assign rojo     = (state == ROJO);
endmodule
