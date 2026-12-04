// Detector de la secuencia 1-0-1 (maquina de Mealy): z vale 1 cuando llega el ultimo 1.
module detector_101 (
    input  clk,
    input  reset,
    input  x,
    output z
);
    localparam S0 = 2'd0;   // nada visto
    localparam S1 = 2'd1;   // se vio "1"
    localparam S2 = 2'd2;   // se vio "10"

    reg [1:0] state;

    always @(posedge clk or posedge reset) begin
        if (reset)
            state <= S0;
        else begin
            case (state)
                S0: state <= x ? S1 : S0;
                S1: state <= x ? S1 : S2;
                S2: state <= x ? S1 : S0;
                default: state <= S0;
            endcase
        end
    end

    // Mealy: la salida depende del estado y de la entrada.
    assign z = (state == S2) && x;
endmodule
